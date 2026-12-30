import base64
import io
import unittest
from unittest.mock import patch

from fastapi import HTTPException
from PIL import Image
from pydantic import ValidationError

from app.routers.similarity import Batch, Photo, batch, fingerprint


class SimilarityTests(unittest.TestCase):
    def test_bounded_inputs_and_degradation(self):
        with self.assertRaises(ValidationError):
            Batch(query="fan", candidates=["broken"] * 33)
        with self.assertRaises(ValidationError):
            Photo(image="https://example.invalid/test", url="file")
        with self.assertRaises(HTTPException):
            fingerprint(Photo(image="not an encoded image"))
        with patch("app.routers.similarity.encoder", return_value=None):
            with self.assertRaises(HTTPException) as error:
                batch(Batch(query="fan", candidates=["broken fan"]))
            self.assertEqual(error.exception.status_code, 503)

    def test_perceptual_hash(self):
        def compute(width, brightness):
            img = Image.new("L", (width, width))
            for x in range(width):
                img.paste(brightness + int(150 * abs(x / width - .5)), (x, 0, x+1, width))
            out = io.BytesIO()
            img.save(out, "JPEG")
            return fingerprint(Photo(image=base64.b64encode(out.getvalue()).decode()))["hash"]
        first = compute(160, 10)
        second = compute(320, 30)
        self.assertEqual(len(first), 16)
        self.assertLessEqual((int(first, 16) ^ int(second, 16)).bit_count(), 8)
