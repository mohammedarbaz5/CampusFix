# CampusFix+ photo analysis

This FastAPI service runs independently of Spring Boot. It can check a photo's quality and highlight visual patterns with OpenCV. A local general YOLO model adds object recognition. Campus damage detection requires a separately trained, reviewed checkpoint.

**Current limit.** The local dataset audit on 29 December 2026 found no images or labels in any split and no review manifest. No campus model was trained or evaluated. A detected object alone cannot establish that it needs repair. A line may be a seam and a discolored area may be a shadow. Students review the report and staff verify the problem.

## Run locally

Use Python 3.11 from this directory. On Windows, run the following commands in PowerShell.

```powershell
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe run.py
```

The default address is [127.0.0.1 on port 8000](http://127.0.0.1:8000/docs). Settings come from the environment or a private `.env` following [.env.example](.env.example). The frontend uses `VITE_VISION_API_URL` or `http://localhost:8000`. The default browser origins are localhost and 127.0.0.1 on port 5173. Keep this unauthenticated development service on loopback.

- Place trusted general detection weights at `yolov8n.pt` or set `YOLO_MODEL_NAME` to a local detection checkpoint. Relative model paths resolve from this directory. Model files, experiment output and private photos are ignored by Git.
- `VISION_DEVICE=auto` chooses CUDA when available and otherwise uses CPU. A forced CUDA configuration requires CUDA. The detector loads local files once at startup and disables Ultralytics downloads and automatic package installation.
- Check [health](http://127.0.0.1:8000/health) for the device, loaded models, SHA-256 versions, availability and request counters. A healthy general model can coexist with a disabled custom model. With neither model loaded, status is `degraded` and the quality checks and pattern analysis still work.
- The [duplicate matching endpoints](../project-knowledge/DUPLICATE_DETECTION.md) share this process. They do not require the campus detector. Read the [database policy](../project-knowledge/DATABASE_ACCESS_POLICY.md) before any live portal testing.

## Model setup

No model weights are distributed with the repository. Use trusted local files and check their provenance before loading them. The [requirements](requirements.txt) specify minimum versions. For repeatable experiments retain the package versions and checkpoint digest recorded by the runner.

### General object detection

The default model is [Ultralytics YOLOv8n](https://docs.ultralytics.com/models/yolov8/), the nano detection model. Download [yolov8n.pt from the v8.3.0 asset release](https://github.com/ultralytics/assets/releases/download/v8.3.0/yolov8n.pt) into `campusfix-vision/yolov8n.pt`. The [training config](configs/train_config.yaml) expects that path even when the inference variable `YOLO_MODEL_NAME` is overridden.

From this directory use `Get-FileHash -Algorithm SHA256 -LiteralPath .\yolov8n.pt` in PowerShell or `sha256sum yolov8n.pt` on Linux. The local reference file is 6,549,796 bytes and has SHA-256 `f59b3d833e2ff32e194b5bb8e08d211dc7c5bdf144b90d2c8412c47ccfc83b36`. This is a local fingerprint. Confirm the artifact with its source before trusting a different digest. The service reports the general model digest and enforces a configured digest for the custom model.

Review the [Ultralytics AGPL-3.0 and Enterprise terms](https://www.ultralytics.com/license) for the library, pretrained weights and any derived checkpoint before distribution or deployment. The repository license does not grant rights to third-party models or training data. Keep any approved custom version in restricted artifact storage with its evaluation, license, exact class order and digest. Obtain owner approval before publishing a release asset or enabling Git LFS.

### Optional text similarity

The [similarity router](app/routers/similarity.py) uses [sentence-transformers/all-MiniLM-L6-v2](https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2) on CPU. The model card lists Apache-2.0. This optional integration remains unverified. It is excluded from the base dependencies.

With the virtual environment activated, use the following commands on a machine authorized to download the model. The [Hub download tool](https://huggingface.co/docs/huggingface_hub/en/guides/download) caches the repository, including the model, tokenizer and pooling configuration. Keep that cache private and use the same account and cache location for inference.

```powershell
python -m pip install sentence-transformers huggingface_hub
hf download sentence-transformers/all-MiniLM-L6-v2 --include "*.json" "*.txt" "*.safetensors" "1_Pooling/*"
$env:CAMPUSFIX_SEMANTIC = "1"
python run.py
```

On Unix set `export CAMPUSFIX_SEMANTIC=1` before starting Python. The router reads this switch from the process via `os.getenv`. A Pydantic `.env` entry alone will not enable it. The loader resolves the model ID from the local cache without remote code. Record the downloaded snapshot revision for reproducibility. No revision or file checksum is pinned in the application. With the switch off or files missing, the batch endpoint returns 503 and Java can use its other matching signals. There is no CLIP model in this pipeline.

## Analyze one photo

Send a multipart `file` to `POST /api/v1/vision/analyze`. The service accepts a still JPEG, PNG or WebP up to 5 MiB, 16 million pixels and 8,192 pixels per side by default. It checks the declared and actual formats and applies EXIF orientation. A second simultaneous analysis returns 503. After the default 22-second timeout the client receives 504 and the worker stays reserved until processing finishes. The student can keep the photo and complete the report manually.

| Result | Meaning |
|---|---|
| `POOR_QUALITY` | No drafts. Show retake guidance or continue manually. |
| `UNKNOWN` | No supported defect or pattern. A recognized asset may offer an opt-in inspection request. |
| `UNCERTAIN` | A visual pattern, a weak prediction or several strong predictions need the student's choice. |
| `REVIEW` | Exactly one strong campus prediction can prefill an untouched photo report. The student can edit it. |

[Response models](app/models/schemas.py) define the full contract. The numbered preview matches the order of `suggestions`. Each suggestion names its source, zero-based detection index, region, title, description, category and priority. Pixel boxes refer to the oriented photo. The annotated JPEG preview is at most 1,280 pixels on its longest side.

| Source | Output | Interpretation |
|---|---|---|
| `general_yolo` | `object_detection` | A model score for an object. The default threshold is 0.25. |
| `custom_yolo` | `defect_detection` | A candidate from the five campus classes. The default threshold is 0.40 and the strong threshold is 0.70. |
| `opencv` | `damage_analysis.indicators` | Unscored line or discoloration patterns. |

Scores are model outputs. No probability calibration or field accuracy has been established. The [mapper](app/services/mapper.py) keeps physical severity unassessed and requires human review. It never assigns critical priority. Without a default draft, the legacy category and priority are Other and Medium, and recommendation confidence is null. `GET /api/v1/vision/categories` lists mappings.

The [photo form](../campusfix-plus/src/pages/student/StudentAiReport.jsx) can apply one editable draft. The [manual form](../campusfix-plus/src/pages/student/StudentReport.jsx) can apply category and priority without changing the student's text. Both use the [review card](../campusfix-plus/src/components/ui/AIAnalysisCard.jsx). The [metadata helper](../campusfix-plus/src/utils/photoAnalysis.js) ties the result to the chosen file and sends the same structured analysis for duplicate checks and submission. The original file uses the existing evidence upload. The local file object and preview bytes stay out of the analysis JSON.

## Prepare a reviewed dataset

Obtain permission from the campus data owner and transfer reviewed images and labels privately. The [collection checklist](docs/DATASET_COLLECTION_CHECKLIST.md) describes targets only. The [dataset research](docs/PUBLIC_DATASET_RESEARCH.md) is a list of leads requiring independent license and quality checks. Follow the [collection guide](docs/DATASET_COLLECTION_GUIDE.md) and [annotation guide](docs/ANNOTATION_GUIDE.md). Use authorized photos with identifying details removed. Keep related views of the same incident or physical site in a single split. Use the exact [class order](datasets/campus_damage/data.yaml) for structural, water, electrical, furniture and ceiling damage.

1. Run `python -m dataset_tools.experiment audit` to create the empty split directories and check readiness. An empty dataset fails the readiness checks even if its file format is valid.
2. Place images in `datasets/campus_damage/images/{train,val,test}` and matching YOLO text files in `labels/{train,val,test}`. Use unique stems. Provide an empty text file for each reviewed negative. Missing labels need review.
3. For a bulk import, first run `python -m dataset_tools.importer --source-dir incoming --target-dir datasets/campus_damage --dry-run`. Check the class mapping and group assignments before importing. Use `python -m dataset_tools.validator --dataset-dir datasets/campus_damage` and `python -m dataset_tools.stats --dataset-dir datasets/campus_damage` to inspect the result.
4. Run `python -m dataset_tools.generate_annotations` to render human annotations under `review/`. Check the boxes and negative images. This tool produces previews only.
5. Create a private `datasets/campus_damage/review.csv` with the header below and one row for each final filename including its extension. Use a stable group identifier and an attributable source. Set `authorized` and `reviewed` to `yes` only after those checks. Scenario is optional.

```csv
filename,group,source,authorized,reviewed,scenario
```

Run the audit again. Each split needs every class and reviewed negatives. Resolve all reported issues including duplicate images, group overlap, invalid boxes and missing or stale manifest entries. A passing audit gives a dataset digest. It checks recorded approvals and structure. Human reviewers remain responsible for permissions, label quality, split independence and representative coverage.

## Train, evaluate and deploy

Only proceed after dataset review. Use a new run ID for each training run. The single-class pilot configuration is an experimental reference and cannot supply the five-class inference checkpoint. The [experiment runner](dataset_tools/experiment.py) records the dataset digest, checkpoint digest, [configuration](configs/train_config.yaml), device, environment and elapsed time under `runs/train/`.

```powershell
python -m dataset_tools.experiment train --run campus-v1
python -m dataset_tools.experiment val --run campus-v1 --threshold 0.40
python -m dataset_tools.experiment test --run campus-v1 --threshold 0.40
```

Choose the operating threshold on validation data. Freeze the model and threshold before the independent test. Review mAP at IoU 0.50 and 0.50–0.95, one-to-one matching at IoU 0.50, precision, recall, F1, false alarms on negatives, scenario breakdowns and latency. Inspect mistakes per class. These example commands do not establish model readiness.

After approval, set `CAMPUS_WEIGHTS` to the trusted local `weights/best.pt` and `CAMPUS_SHA256` to its independently verified full digest. Use the evaluated threshold. Restart the vision process and check the custom model state and version. A missing file, digest mismatch or wrong taxonomy leaves campus detection unavailable. To roll back, restore the previously approved file and digest or unset both variables and restart the vision process.

## Local checks

```powershell
python -m pytest -q tests
python benchmark.py
python -m dataset_tools.experiment audit
```

Use the virtual environment's Python. The benchmark runs synthetic examples for behavior and timing. It cannot measure campus accuracy. See [verification and remaining limits](../project-knowledge/IMPLEMENTATION_STATUS.md#enhanced-ai-issue-detector).


