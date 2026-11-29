
import os
import io
import tempfile
import inspect
from pathlib import Path

from flask import Flask, request, jsonify, send_file
from gradio_client import Client, handle_file
from PIL import Image, ImageOps, features, UnidentifiedImageError

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = 15 * 1024 * 1024

SPACE_ID = "yisol/IDM-VTON"


@app.get("/health")
def health():
    return jsonify({
        "status": "running",
        "model": SPACE_ID,
        "avif_supported": features.check("avif"),
        "hf_token_configured": bool(os.getenv("HF_TOKEN"))
    })


def prepare_image(source, target):
    with Image.open(source) as image:
        image = ImageOps.exif_transpose(image)
        image = image.convert("RGB")
        image.thumbnail((1536, 2048))
        image.save(target, format="PNG")



def create_client(directory):
    return Client(
        SPACE_ID,
        token=os.getenv("HF_TOKEN") or None,
        download_files=str(directory),
        verbose=True
    )



@app.post("/tryon")
def tryon():
    stage = "validation"

    try:
        person = request.files.get("person_image")
        garment = request.files.get("garment_image")

        if not person or not garment:
            return jsonify({
                "error": "Thiếu ảnh người hoặc ảnh sản phẩm"
            }), 400

        with tempfile.TemporaryDirectory() as directory:

            person_path = Path(directory) / "person.png"
            garment_path = Path(directory) / "garment.png"

            stage = "image_conversion"

            print("[1/5] Dang chuyen doi anh...", flush=True)

            prepare_image(person.stream, person_path)
            prepare_image(garment.stream, garment_path)

            stage = "huggingface_connection"

            print("[2/5] Dang ket noi Hugging Face...", flush=True)

            client = create_client(directory)

            stage = "model_prediction"

            print("[3/5] IDM-VTON dang xu ly...", flush=True)

            result = client.predict(
                {
                    "background": handle_file(str(person_path)),
                    "layers": [],
                    "composite": None
                },
                handle_file(str(garment_path)),
                "Upper body clothing",
                True,
                False,
                20,
                42,
                api_name="/tryon"
            )

            stage = "result_processing"

            print("[4/5] Dang doc anh ket qua...", flush=True)

            result_path = (
                result[0]
                if isinstance(result, (list, tuple))
                else result
            )

            if isinstance(result_path, dict):
                result_path = result_path.get("path")

            if not result_path:
                raise RuntimeError("AI khong tra ve duong dan anh")

            if not Path(result_path).is_file():
                raise RuntimeError("Khong tim thay anh ket qua")

            output = io.BytesIO()

            with Image.open(result_path) as image:
                image.convert("RGB").save(output, format="PNG")

            output.seek(0)

            print("[5/5] Thu do thanh cong!", flush=True)

            return send_file(output, mimetype="image/png")

    except UnidentifiedImageError:
        app.logger.exception("Invalid image")

        return jsonify({
            "error": "Không đọc được định dạng ảnh",
            "stage": stage
        }), 400

    except Exception as e:
        app.logger.exception("Try-on failed at %s", stage)

        return jsonify({
            "error": "Không thể xử lý thử đồ AI",
            "stage": stage,
            "exception": type(e).__name__
        }), 503


if __name__ == "__main__":
    print("====================================")
    print("REALNIKE AI VIRTUAL TRY-ON")
    print("Model: IDM-VTON")
    print("Server: http://127.0.0.1:5001")
    print("====================================")

    app.run(
        host="127.0.0.1",
        port=5001,
        debug=False
    )
