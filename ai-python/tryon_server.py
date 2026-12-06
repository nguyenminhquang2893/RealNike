"""RealNike V14.2: free IDM-VTON demo, independent result download."""
import os
import io
import tempfile
import time
import threading
from pathlib import Path
from urllib.parse import urljoin, urlsplit, quote

import httpx
from flask import Flask, request, jsonify, send_file
from gradio_client import Client, handle_file
from PIL import Image, ImageOps, UnidentifiedImageError

app = Flask(__name__)
app.config['MAX_CONTENT_LENGTH'] = 15 * 1024 * 1024
Image.MAX_IMAGE_PIXELS = 20_000_000
SPACE_ID = 'yisol/IDM-VTON'
try:
    STEPS = max(20, min(40, int(os.getenv('TRYON_STEPS', '20'))))
except ValueError:
    STEPS = 20
_client = None
_client_lock = threading.Lock()
_slots = threading.BoundedSemaphore(1)
MAX_RESULT = 20 * 1024 * 1024

@app.get('/')
@app.get('/health')
def health():
    return jsonify(status='running', model=SPACE_ID, provider='Hugging Face',
                   steps=STEPS, download_strategy='separate',
                   hf_token_configured=bool(os.getenv('HF_TOKEN')))


def prepare_image(source, target):
    with Image.open(source) as image:
        image = ImageOps.exif_transpose(image).convert('RGB')
        image.thumbnail((768, 1024))
        image.save(target, format='JPEG', quality=85)


def create_client():
    global _client
    with _client_lock:
        if _client is None:
            _client = Client(SPACE_ID, token=os.getenv('HF_TOKEN') or None,
                             verbose=False, download_files=False,
                             httpx_kwargs={'timeout': httpx.Timeout(180, connect=20)})
        return _client


def result_url(client, result):
    first = result[0] if isinstance(result, (tuple, list)) else result
    if not isinstance(first, dict):
        if hasattr(first, 'model_dump'):
            first = first.model_dump()
        elif hasattr(first, 'path'):
            first = {'path': first.path, 'url': getattr(first, 'url', None)}
        else:
            raise ValueError('Unexpected remote result type')
    base = client.src.rstrip('/') + '/'
    # Modern Gradio exposes an API prefix; older versions expose file= at root.
    prefix = getattr(client, 'src_prefixed', None) or urljoin(base, getattr(client, 'api_prefix', ''))
    remote = first.get('url')
    if remote:
        url = urljoin(base, remote)
    elif first.get('path'):
        url = prefix.rstrip('/') + '/file=' + quote(first['path'], safe='/')
    else:
        raise ValueError('No result URL')
    parsed, origin = urlsplit(url), urlsplit(base)
    if parsed.scheme != 'https' or parsed.netloc != origin.netloc or parsed.username or parsed.password:
        raise ValueError('Unexpected result origin')
    return url


def download_result(client, url, transport=None):
    # Never retry inference. Only repeat the GET of the already generated image.
    # Do not follow redirects with HF authentication headers to another origin.
    retry_codes = {408, 429, 500, 502, 503, 504}
    deadline = time.monotonic() + 80
    with httpx.Client(timeout=httpx.Timeout(20, connect=10),
                      headers=client.headers, cookies=getattr(client, 'cookies', {}),
                      follow_redirects=False, transport=transport) as http:
        for attempt in range(3):
            try:
                data = io.BytesIO()
                with http.stream('GET', url) as response:
                    response.raise_for_status()
                    for chunk in response.iter_bytes(65536):
                        if time.monotonic() > deadline:
                            raise httpx.ReadTimeout('Result download deadline exceeded')
                        if data.tell() + len(chunk) > MAX_RESULT:
                            raise ValueError('Result too large')
                        data.write(chunk)
                data.seek(0)
                # Validate the image before returning it to Java.
                with Image.open(data) as image:
                    output = io.BytesIO()
                    image.convert('RGB').save(output, format='PNG')
                output.seek(0)
                return output
            except (httpx.TransportError, httpx.HTTPStatusError) as exc:
                if isinstance(exc, httpx.HTTPStatusError) and exc.response.status_code not in retry_codes:
                    raise
                if attempt == 2 or time.monotonic() + 2 >= deadline:
                    raise
                app.logger.warning('Retry result download (%s/3): %s', attempt + 2, type(exc).__name__)
                time.sleep(attempt + 1)
    raise RuntimeError('No result')


@app.post('/tryon')
def tryon():
    person = request.files.get('person_image')
    garment = request.files.get('garment_image')
    if not person or not garment:
        return jsonify(error='Thiếu ảnh người hoặc ảnh sản phẩm'), 400
    if not _slots.acquire(blocking=False):
        return jsonify(error='AI đang xử lý một yêu cầu khác. Vui lòng thử lại sau.', stage='queue'), 429
    stage = 'image_conversion'
    started = time.monotonic()
    try:
        with tempfile.TemporaryDirectory() as directory:
            person_path = Path(directory) / 'person.jpg'
            garment_path = Path(directory) / 'garment.jpg'
            print('[1/5] Dang chuyen doi anh...', flush=True)
            prepare_image(person.stream, person_path)
            prepare_image(garment.stream, garment_path)
            stage = 'huggingface_connection'
            print('[2/5] Dang ket noi Hugging Face...', flush=True)
            client = create_client()
            stage = 'model_prediction'
            print(f'[3/5] IDM-VTON: cho GPU va xu ly ({STEPS} steps)...', flush=True)
            result = client.predict({'background': handle_file(str(person_path)),
                                     'layers': [], 'composite': None},
                                    handle_file(str(garment_path)), 'Upper body clothing',
                                    True, False, STEPS, 42, api_name='/tryon')
            stage = 'result_download'
            print('[4/5] AI da tra ket qua. Dang tai anh chinh...', flush=True)
            output = download_result(client, result_url(client, result))
            print(f'[5/5] Thu do thanh cong! {time.monotonic()-started:.1f}s', flush=True)
            return send_file(output, mimetype='image/png')
    except (UnidentifiedImageError, Image.DecompressionBombError):
        return jsonify(error='Không đọc được ảnh hợp lệ.', stage=stage), 400 if stage == 'image_conversion' else 502
    except httpx.TimeoutException:
        app.logger.exception('AI timeout at %s', stage)
        return jsonify(error='Máy chủ AI hoặc đường truyền phản hồi quá chậm.', stage=stage, exception='ReadTimeout'), 504
    except Exception as exc:
        app.logger.exception('AI failed at %s', stage)
        return jsonify(error='Không thể xử lý thử đồ AI. Kiểm tra hạn mức GPU và kết nối.',
                       stage=stage, exception=type(exc).__name__), 503
    finally:
        _slots.release()


if __name__ == '__main__':
    print(f'REALNIKE AI V14.2 | {SPACE_ID} | steps={STEPS}', flush=True)
    app.run(host='127.0.0.1', port=5001, debug=False, threaded=True)
