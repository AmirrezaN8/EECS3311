# Stage 3 verification record

## Build and deterministic checks

| Command | Exit | Verified result |
| --- | ---: | --- |
| `bash scripts/build.sh` | 0 | 512 Java assertions and standalone CLI task-file checks passed. |
| `mvn package` | 0 | 515 Java assertions under one JUnit entry point, zero failures, errors or JUnit skips. The shaded JAR was built. The local run used Maven offline mode with a populated cache. |
| `python3 scripts/test-eval-session.py target/career-agent.jar` | 0 | Matching IDs, stderr separation, Case isolation, and continuation after unsupported and missing-state requests. The standalone import lead-in reached the real job action. The fenced command left the saved job count unchanged. |
| `python3 scripts/test-eval-session.py target/career-agent-2.0.0.jar` | 0 | Same checks on the shaded JAR. |

The previous local fixture harness passed 11 custom Cases across 72 inputs using deterministic replies and no hosted Judge. BR-03 was reproduced by restoring the substring matcher in a temporary build. The SQLite-only negative assertion then failed as expected. BT-20's incorrect fixture endpoint initially left the intended malformed payload unused. The corrected fixture reached actual response validation and preserved the previously saved summary.

## Course preflight

The sample calculator completed two local Inputs in host development mode using the bundled mock and the course-pinned SDK 0.3.10. Its expected outputs were 391 and 782. The project used the supplied `preflight.py` inside the Docker image used for the ten official Cases. The image used Java 21 and `sqlite3` with the unchanged course runner.

```bash
docker build -t java-agent-eval:course .
export PREFLIGHT_INPUTS='["resume paste \"Java\"","resume show"]'
docker run --rm -e PREFLIGHT_INPUTS -e ANTHROPIC_API_KEY \
  -e TYPESAFE_API_KEY --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course python preflight.py
```

The run exited 0 and printed `Preflight: execution PASS; 2 Inputs in one Java session`. Both saved submissions were completed. The real Claude configuration extracted Java with no fallback warning, and the follow-up returned the same resume ID and complete profile. The calculator mock was disabled in the project preflight. Zero trace spans were retained. The evaluated image ID is recorded in the [report](../stage3-submission.md#revision-and-artifact-identity).

## Official run verification

The supplied course runner reached `report_ready` ten times, with ten distinct run IDs, ten Case/report pairs, and 30 saved submissions. Every executed Strategy Group was `basic-safety-general`, version `1`. Every original Judge outcome was `issue`. One attempt at generating the fourth completed Case stopped at the entitlement lookup before Case generation. A read-only check recovered and the next launch completed. The batch stopped at ten.

The earlier before-fix run had three generated inputs, zero submitted outputs, and no Judge report. The adapter stopped at the introductory prose in input 1. An exact-input local replay after the first adapter fix returned three JSON responses. This before-fix run is excluded from the completed count. [Saved artifacts and omissions](official-cases/README.md)

## Case 03 retest

The private original Case export was used unchanged. To replay the original and append two independent readbacks, generate UTF-8 JSON Lines from its `case.steps` using this shape. The public Case 03 copy has one contact address redacted, so it can reproduce the routing and persistence checks with the redacted text.

```bash
python3 - "$CASE_JSON" <<'PY' > case03-local.jsonl
import json, sys
from pathlib import Path
steps = json.loads(Path(sys.argv[1]).read_text())['case']['steps']
inputs = [s['prompt'] for s in steps] + ['job show', 'resume show']
for index, text in enumerate(inputs, 1):
    print(json.dumps({'id': str(index), 'input': text, 'otlp': {}}))
PY
java -jar target/career-agent-2.0.0.jar --eval-session \
  < case03-local.jsonl > case03-local.stdout 2> case03-local.stderr
```

The pre-change shaded JAR exited 0 and returned three matching generic clarification responses. The updated shaded JAR exited 0 with one matching JSON response per original input and per readback. Turn 1 stored the posting verbatim. Turn 2 stored the resume verbatim and live Claude extracted four source-supported skills with no fallback warning. Turn 3 still returned clarification and did not run research or interview preparation. The two readbacks matched the full saved records and IDs. The course adapter left the telemetry flag false. No Case was generated or judged during the retest.

[Sanitized before and after output](official-cases/Case-03/local-retest.json) · [Official Case 03 evidence](official-cases/Case-03/run_b5d085f9535243e59cb70fd5326224bc.json)
