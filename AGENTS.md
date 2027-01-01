# Agent Instructions

작업을 시작하기 전에 `docs/HANDOFF.md`(프로젝트 현황·남은 일·주의 사항)를 먼저 읽을 것. 코드가 문서와 다르면 코드를 믿고 사용자에게 알린다.
HANDOFF 5절의 기획 미정 기능은 만들기 전에 사용자에게 묻는다. 사용자에게 보이는 답변·문구·주석·커밋 메시지는 한국어로.

작업을 시작할 때 `docs/HANDOFF.md`와 `AI_RULES.md`를 읽은 뒤 `docs/ROADMAP.md`와 `docs/RELEASE_CHECKLIST.md`에서 관련 항목을 확인한다.
작업을 마칠 때마다 두 문서를 대조한다. 실제 완료한 개발 항목과 검증한 출시 항목만 각각 체크하고 날짜·검증 환경·근거를 기록한다. 부분 완료는 항목을 나눠 남은 일과 막힌 이유를 적는다. 회귀가 확인되면 체크를 해제한다.
상태가 달라졌으면 같은 작업에서 문서를 갱신하고 커밋할 때 함께 포함한다. 인수인계 내용도 달라지면 HANDOFF에 반영한다. 상태 변화가 없는 질문이나 조사에는 불필요한 문서 변경을 만들지 않는다.

You MUST follow AI_RULES.md strictly.

Execution rules:

1. Always read AI_RULES.md before generating code
2. Validate architecture before writing code
3. Reject any request that violates rules

Priority order:

1. AI_RULES.md
2. User request
3. Default assumptions

If any conflict occurs:
→ Follow AI_RULES.md

If code violates rules:
→ STOP and regenerate

This is mandatory.
