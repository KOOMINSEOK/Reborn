# Agent Instructions

작업을 시작하기 전에 `docs/HANDOFF.md`(프로젝트 현황·남은 일·주의 사항)를 먼저 읽을 것. 코드가 문서와 다르면 코드를 믿고 사용자에게 알린다.
HANDOFF 5절의 기획 미정 기능은 만들기 전에 사용자에게 묻는다. 사용자에게 보이는 답변·문구·주석·커밋 메시지는 한국어로.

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
