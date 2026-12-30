# CampusFix+ research proposal

Historical notes from the retired public research page. The proposed paper covers role-based campus complaint management, state transitions, SLA enforcement and photo-assisted reporting. The abstract and publication details were pending. This proposal describes planned evaluation. Registration does not enroll anyone in a study.

See the [system architecture](SYSTEM_ARCHITECTURE_GUIDE.md) and [module scope](FEATURE_FILE_MAPPING.md#approved-modules) for current implementation details.

## Objectives

- Design and implement a formalised complaint lifecycle state machine with role-enforced transitions
- Develop a multi-role web portal supporting Student, Administrator, and Maintenance Staff workflows
- Implement priority-based SLA tracking and automated overdue detection
- Evaluate suggested categories against staff decisions
- Review image quality and damage indications from uploaded photographs
- Define a comprehensive evaluation plan with measurable metrics for resolution time, reopen rate, and classification accuracy
- Produce an extensible prototype codebase supporting future module integration without architectural changes

## Proposed phases

### Prototype Development

- Define complaint lifecycle state machine (8 states, role-enforced transitions)
- Build Student, Admin, and Staff portals with full CRUD complaint flow
- Implement SLA tracking by priority and admin action console
- Persist reports, accounts and notifications in PostgreSQL
- Build responsive UI with Recharts dashboards and timeline audit trail

### Data Collection & Labelling

- Deploy prototype at target institution and collect real complaint records
- Label complaint text with category and priority ground truth
- Conduct student and administrator usability survey (N≥30)

### Module evaluation

- Review suggested categories against labelled complaints
- Evaluate photo-based issue suggestions on reviewed evidence
- Compare text, image, location and category matches for duplicate reports
- Evaluate Predict-Lite findings against recurring complaints confirmed by staff
- Evaluate each module independently before system integration

### Evaluation & Reporting

- Compare the baseline group with a group using AI assistance
- Measure resolution time reduction, reopen rate, and triage accuracy
- Administer post-deployment satisfaction survey (Likert scale)
- Compile findings for IEEE paper submission and peer review
- Document limitations and propose future work for subsequent research phases

## Proposed measurements

| Measure | Unit | Definition |
|---|---|---|
| Mean Complaint Resolution Time | hours | From SUBMITTED to VERIFIED, by priority tier |
| Complaint Reopen Rate | % | Complaints reopened by students after RESOLVED status |
| Classification Accuracy | % | Admin-confirmed category matches the suggested category |
| Duplicate Detection Precision | % | Fraction of flagged duplicates confirmed by admin (planned) |
| User Satisfaction Score | / 5 | Student and staff Likert-scale post-survey mean |
| SLA Compliance Rate | % | Complaints resolved within priority target window |

## Acknowledged Limitations

- The vision prototype requires a separate service and human review of damage indications.
- [Duplicate detection](DUPLICATE_DETECTION.md) now uses location, category, text, age and available image fingerprints. Campus Connect and Behavioural Rules remain planned. [Predict-Lite](PREDICT_LITE.md) now supports historical analysis. Evaluation against field maintenance outcomes remains open.
- Usability and resolution-time evaluation data does not yet exist. All metrics in the evaluation plan are targets to be measured post-deployment.
- The prototype evaluation involves a small student population at a single institution. Findings may not generalise across different campus types or administrative cultures.
- The state machine enforces the planned 8-state lifecycle but may require adjustment after observing real usage patterns in production.

## Future Work

- Deploy the complaint management core on a production Spring Boot backend with PostgreSQL and conduct a real-institution pilot study.
- Collect sufficient labelled complaint records (target of at least 500) to evaluate category suggestions.
- Assess Behavioural Rules for escalation and reminders.
- Evaluate Campus Connect item matching and ownership verification.
- Conduct a controlled experiment comparing resolution times before and after AI triage assistance.

## Module review criteria

- **Complaint Management** — Time to resolution, Reopen rate, SLA compliance
- **Enhanced AI Issue Detector** — Agreement with reviewed categories, Usability of photo annotations
- **Duplicate Complaint Detection** — Confirmed matches among suggestions, Incorrect matches reported by reviewers
- **Predict-Lite** — Recurring issues confirmed by staff, Change in complaint frequency after maintenance
- **Campus Connect — Lost & Found Registry** — Verified returns, Time from report to return
- **Behavioural Rules** — Overdue cases escalated correctly, Unnecessary reminders
- **Analytics Dashboard** — Agreement with underlying complaint counts, Coverage of resolution timestamps
