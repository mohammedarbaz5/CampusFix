"""Review human YOLO annotations and render previews. Never infer or invent labels."""
import argparse
from pathlib import Path

import cv2

from dataset_tools.validator import DatasetValidator, VALID_IMAGE_EXTS


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dataset-dir", type=Path, default=Path("datasets/campus_damage"))
    args = parser.parse_args()
    root = args.dataset_dir
    validator = DatasetValidator(root)
    report = validator.validate()
    if not report.is_valid:
        parser.error("Fix validator errors before visual review.")
    for split in report.split_summary:
        previews = root / "review" / split
        previews.mkdir(parents=True, exist_ok=True)
        for path in (root / "images" / split).iterdir():
            if path.suffix.lower() not in VALID_IMAGE_EXTS or path.name.startswith("."):
                continue
            image = cv2.imread(str(path))
            h, w = image.shape[:2]
            label = root / "labels" / split / (path.stem + ".txt")
            for line in label.read_text(encoding="utf-8").splitlines():
                if not line.strip():
                    continue
                cid, x, y, bw, bh = map(float, line.split())
                corner = (round((x-bw/2)*w), round((y-bh/2)*h))
                end = (round((x+bw/2)*w), round((y+bh/2)*h))
                cv2.rectangle(image, corner, end, (0, 165, 255), 2)
                cv2.putText(image, validator.names[int(cid)], (corner[0], max(15, corner[1])),
                            cv2.FONT_HERSHEY_SIMPLEX, 0.55, (0, 165, 255), 2)
            if not cv2.imwrite(str(previews / (path.stem + ".jpg")), image):
                raise OSError("Could not write preview")
    print(f"Rendered {report.total_images} previews. Check every box and negative before approval.")


if __name__ == "__main__":
    main()
