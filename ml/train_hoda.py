"""Train a multi-output CNN on the Hoda Persian Handwritten Digit dataset and export to TFLite."""

import os
import urllib.request
from pathlib import Path

import cv2
import matplotlib.pyplot as plt
import numpy as np
import scipy.io
import tensorflow as tf
from tensorflow import keras
from tensorflow.keras import layers

SEED = 42
np.random.seed(SEED)
tf.random.set_seed(SEED)

ROOT_DIR = Path(__file__).resolve().parent.parent
DATA_DIR = Path(__file__).resolve().parent / "data"
MAT_PATH = DATA_DIR / "Data_hoda_full.mat"
HISTORY_PLOT_PATH = Path(__file__).resolve().parent / "training_history.png"
TFLITE_OUTPUT_PATH = ROOT_DIR / "android" / "app" / "src" / "main" / "assets" / "persian_digit_cnn.tflite"

HODA_URLS = [
    "https://raw.githubusercontent.com/Alireza-Akhavan/ML-notebooks/master/dataset/Data_hoda_full.mat",
    "https://raw.githubusercontent.com/mcnakhaee/keras_tutorials_in_farsi/master/Data_hoda_full.mat",
]


def download_hoda_mat(dest: Path) -> None:
    """Download Data_hoda_full.mat if not already cached locally."""
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and dest.stat().st_size > 1_000_000:
        print(f"Using cached dataset: {dest} ({dest.stat().st_size:,} bytes)")
        return

    last_err = None
    for url in HODA_URLS:
        try:
            print(f"Downloading Hoda dataset from {url} ...")
            urllib.request.urlretrieve(url, dest)
            if dest.exists() and dest.stat().st_size > 1_000_000:
                print(f"Downloaded successfully: {dest} ({dest.stat().st_size:,} bytes)")
                return
        except Exception as exc:
            last_err = exc
            print(f"Download failed from {url}: {exc}")

    raise RuntimeError(f"Could not download Data_hoda_full.mat from any mirror: {last_err}")


def normalize_digit(img: np.ndarray) -> np.ndarray:
    """Normalize a raw digit image identically to the Android preprocessor.

    1. Ensure ink is bright (> 0) on a 0 background.
    2. Crop tight bounding box around non-zero ink.
    3. Resize preserving aspect ratio so longest side is 20 px.
    4. Center on a 28x28 black canvas and normalize to [0.0, 1.0].
    """
    arr = np.asarray(img, dtype=np.float32)
    if arr.ndim == 3:
        arr = arr[:, :, 0]
    if arr.max() > 1.0:
        arr = arr / 255.0

    # Check border polarity: if borders are bright, invert so ink is bright
    border_vals = np.concatenate([arr[0, :], arr[-1, :], arr[:, 0], arr[:, -1]])
    if float(np.mean(border_vals)) > 0.5:
        arr = 1.0 - arr

    mask = arr > 0.1
    ys, xs = np.where(mask)
    if len(ys) == 0 or len(xs) == 0:
        return np.zeros((28, 28, 1), dtype=np.float32)

    y_min, y_max = int(ys.min()), int(ys.max()) + 1
    x_min, x_max = int(xs.min()), int(xs.max()) + 1
    cropped = arr[y_min:y_max, x_min:x_max]

    h, w = cropped.shape
    scale = 20.0 / max(h, w)
    new_w = max(1, min(20, int(round(w * scale))))
    new_h = max(1, min(20, int(round(h * scale))))
    resized = cv2.resize(cropped, (new_w, new_h), interpolation=cv2.INTER_AREA if scale < 1.0 else cv2.INTER_LINEAR)

    canvas = np.zeros((28, 28), dtype=np.float32)
    y_off = (28 - new_h) // 2
    x_off = (28 - new_w) // 2
    canvas[y_off:y_off + new_h, x_off:x_off + new_w] = np.clip(resized, 0.0, 1.0)
    return canvas[:, :, np.newaxis]


def load_hoda_dataset(mat_path: Path) -> tuple[np.ndarray, np.ndarray]:
    """Load and preprocess all images and labels from Data_hoda_full.mat."""
    mat = scipy.io.loadmat(str(mat_path))
    raw_data = np.squeeze(mat["Data"])
    raw_labels = np.squeeze(mat["labels"]).astype(np.int64)

    n = len(raw_data)
    print(f"Loaded {n} raw Hoda samples. Preprocessing to 28x28...")
    images = np.zeros((n, 28, 28, 1), dtype=np.float32)
    for idx in range(n):
        images[idx] = normalize_digit(raw_data[idx])

    return images, raw_labels


def build_base_cnn() -> tuple[keras.Model, list[tf.Tensor]]:
    """Build the Functional API CNN and return (inference_model, intermediate_outputs)."""
    inp = keras.Input(shape=(28, 28, 1), name="digit_input")

    x = layers.Conv2D(16, (3, 3), padding="same", activation="relu", name="conv1")(inp)
    x = layers.BatchNormalization(name="bn1")(x)
    pool1 = layers.MaxPooling2D((2, 2), name="pool1")(x)  # (14, 14, 16)

    x = layers.Conv2D(32, (3, 3), padding="same", activation="relu", name="conv2")(pool1)
    x = layers.BatchNormalization(name="bn2")(x)
    pool2 = layers.MaxPooling2D((2, 2), name="pool2")(x)  # (7, 7, 32)

    x = layers.Conv2D(48, (3, 3), padding="same", activation="relu", name="conv3")(pool2)
    x = layers.BatchNormalization(name="bn3")(x)
    x = layers.Flatten(name="flatten")(x)
    x = layers.Dropout(0.3, name="drop1")(x)

    dense_hidden = layers.Dense(32, activation="relu", name="dense_hidden")(x)
    x = layers.Dropout(0.2, name="drop2")(dense_hidden)
    probs = layers.Dense(10, activation="softmax", name="probs")(x)

    train_base = keras.Model(inputs=inp, outputs=probs, name="hoda_cnn_base")
    multi_out_model = keras.Model(
        inputs=inp,
        outputs=[pool1, pool2, dense_hidden, probs],
        name="hoda_cnn_multi_output",
    )
    return train_base, multi_out_model


def build_augmented_training_model(base_model: keras.Model) -> keras.Model:
    """Wrap the base CNN with Keras Data Augmentation layers used ONLY during training."""
    aug_inp = keras.Input(shape=(28, 28, 1), name="aug_input")
    x = layers.RandomRotation(factor=15.0 / 360.0, fill_mode="constant", fill_value=0.0)(aug_inp)
    x = layers.RandomTranslation(height_factor=0.10, width_factor=0.10, fill_mode="constant", fill_value=0.0)(x)
    x = layers.RandomZoom(height_factor=(-0.12, 0.12), width_factor=(-0.12, 0.12), fill_mode="constant", fill_value=0.0)(x)
    out = base_model(x)
    return keras.Model(inputs=aug_inp, outputs=out, name="hoda_augmented_trainer")


def save_training_plot(history: keras.callbacks.History, out_path: Path) -> None:
    """Plot and save training/validation accuracy and loss curves."""
    fig, (ax1, ax2) = plt.subplots(1, 2, figsize=(11, 4.2))
    ax1.plot(history.history["accuracy"], label="Train Acc")
    ax1.plot(history.history["val_accuracy"], label="Val Acc")
    ax1.set_title("Hoda CNN Accuracy")
    ax1.set_xlabel("Epoch")
    ax1.set_ylabel("Accuracy")
    ax1.grid(True, alpha=0.3)
    ax1.legend()

    ax2.plot(history.history["loss"], label="Train Loss")
    ax2.plot(history.history["val_loss"], label="Val Loss")
    ax2.set_title("Hoda CNN Loss")
    ax2.set_xlabel("Epoch")
    ax2.set_ylabel("Loss")
    ax2.grid(True, alpha=0.3)
    ax2.legend()

    fig.tight_layout()
    fig.savefig(out_path, dpi=150)
    plt.close(fig)
    print(f"Saved training plot to {out_path}")


def export_and_verify_tflite(
    multi_out_model: keras.Model,
    tflite_path: Path,
    x_test: np.ndarray,
    y_test: np.ndarray,
) -> None:
    """Convert multi-output model to TFLite and verify tensor shapes + accuracy."""
    tflite_path.parent.mkdir(parents=True, exist_ok=True)
    converter = tf.lite.TFLiteConverter.from_keras_model(multi_out_model)
    tflite_bytes = converter.convert()
    tflite_path.write_bytes(tflite_bytes)
    print(f"Exported TFLite model to {tflite_path} ({len(tflite_bytes):,} bytes)")

    interpreter = tf.lite.Interpreter(model_path=str(tflite_path))
    interpreter.allocate_tensors()

    input_details = interpreter.get_input_details()
    output_details = interpreter.get_output_details()
    print("TFLite input details:", [(d["index"], d["name"], tuple(d["shape"]), str(d["dtype"])) for d in input_details])
    print("TFLite output details:")
    shape_map = {}
    for d in output_details:
        shape_tuple = tuple(int(s) for s in d["shape"])
        print(f"  index={d['index']} name={d['name']} shape={shape_tuple} dtype={d['dtype']}")
        shape_map[shape_tuple] = d["index"]

    expected_shapes = {(1, 14, 14, 16), (1, 7, 7, 32), (1, 32), (1, 10)}
    missing = expected_shapes - set(shape_map.keys())
    if missing:
        raise AssertionError(f"Missing expected TFLite output shapes: {missing}")

    input_idx = input_details[0]["index"]
    probs_idx = shape_map[(1, 10)]

    n_eval = min(500, len(x_test))
    correct = 0
    for i in range(n_eval):
        sample = x_test[i : i + 1].astype(np.float32)
        interpreter.set_tensor(input_idx, sample)
        interpreter.invoke()
        probs = interpreter.get_tensor(probs_idx)[0]
        if int(np.argmax(probs)) == int(y_test[i]):
            correct += 1

    tflite_acc = correct / n_eval
    print(f"Verified TFLite accuracy on {n_eval} test samples: {tflite_acc * 100:.2f}%")
    if tflite_acc < 0.95:
        raise AssertionError(f"TFLite accuracy too low: {tflite_acc:.4f}")


def main() -> None:
    download_hoda_mat(MAT_PATH)
    images, labels = load_hoda_dataset(MAT_PATH)

    # Shuffle with fixed seed and split: 50,000 train / 5,000 val / 5,000 test
    rng = np.random.default_rng(SEED)
    perm = rng.permutation(len(images))
    images = images[perm]
    labels = labels[perm]

    n_train = 50_000
    n_val = 5_000
    x_train, y_train = images[:n_train], labels[:n_train]
    x_val, y_val = images[n_train : n_train + n_val], labels[n_train : n_train + n_val]
    x_test, y_test = images[n_train + n_val :], labels[n_train + n_val :]

    print(f"Split sizes -> train: {len(x_train)}, val: {len(x_val)}, test: {len(x_test)}")

    base_model, multi_out_model = build_base_cnn()
    trainer = build_augmented_training_model(base_model)
    trainer.compile(
        optimizer=keras.optimizers.Adam(learning_rate=1e-3),
        loss="sparse_categorical_crossentropy",
        metrics=["accuracy"],
    )

    callbacks = [
        keras.callbacks.ReduceLROnPlateau(
            monitor="val_accuracy", factor=0.5, patience=2, min_lr=1e-5, verbose=1
        ),
        keras.callbacks.EarlyStopping(
            monitor="val_accuracy", patience=4, restore_best_weights=True, verbose=1
        ),
    ]

    history = trainer.fit(
        x_train,
        y_train,
        validation_data=(x_val, y_val),
        epochs=15,
        batch_size=128,
        callbacks=callbacks,
        verbose=2,
    )

    save_training_plot(history, HISTORY_PLOT_PATH)

    # Evaluate base_model directly (without random augmentation)
    base_model.compile(loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    test_loss, test_acc = base_model.evaluate(x_test, y_test, batch_size=256, verbose=0)
    print(f"Final Keras Test Loss: {test_loss:.4f} | Final Keras Test Accuracy: {test_acc * 100:.2f}%")

    export_and_verify_tflite(multi_out_model, TFLITE_OUTPUT_PATH, x_test, y_test)


if __name__ == "__main__":
    main()
