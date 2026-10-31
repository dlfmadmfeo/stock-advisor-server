# stock-advisor-server

`stock-advisor`(Next.js) 앱과 같은 MySQL(`stock_advisor`.`Stock` 테이블)을 공유하는,
KIS 웹소켓 실시간 체결가 기반 상시 실행 워커입니다. Next.js API 라우트는 요청이 올
때만 잠깐 켜졌다 꺼지는 구조라 "항상 붙어있어야 하는 웹소켓 연결"에는 안 맞아서,
이 부분만 별도 Spring Boot 서비스로 분리했습니다.

## 하는 일

1. 시작할 때 관심종목(`application.yml`의 `kis.watchlist`) 각각의 최근 일봉/주봉을
   REST로 미리 받아서 메모리에 캐시
2. KIS 실시간 웹소켓에 연결해서 관심종목들의 체결가(H0STCNT0)를 구독
3. 체결 틱이 올 때마다: 캐시된 히스토리에 "오늘"을 실시간 현재가로 갱신 →
   골든크로스/거래량비율/RSI/52주고저/스크리너 통과 여부를 다시 계산 → 같은 DB의
   `Stock` 테이블에 저장

즉 이 워커는 **가격 관련 필드만** 실시간으로 갱신합니다. 종목 자체의 추가/제외,
이름/업종/시가총액/PER 같은 값은 여전히 `stock-advisor`의 배치 스크립트
(`pnpm refresh-universe`)가 담당합니다.

## 실행 전 준비

- Java 21, Maven (이미 있음)
- `stock-advisor` 쪽 배치를 최소 한 번은 돌려서 MySQL `Stock` 테이블에 종목이
  있어야 합니다 — 이 워커는 DB에 이미 있는 종목만 갱신하고, 새로 만들지는 않아요.
- 환경 변수 (STS4에서: 프로젝트 우클릭 → Run As → Run Configurations →
  Environment 탭에서 추가):
  - `KIS_APP_KEY`, `KIS_APP_SECRET` — `stock-advisor/.env.local`과 동일한 값
  - `KIS_ENV` — `real` 또는 `virtual` (기본값 `real`)
  - `DB_PASSWORD` — DB 비밀번호 (`stock-advisor`와 동일한 값, 저장소에는 넣지 않습니다)

`application.yml`의 DB 접속 정보는
`stock-advisor`와 동일하게 맞춰뒀습니다. 바뀌었으면 여기도 같이 바꿔주세요.

## 실행

STS4에서 Maven 프로젝트로 import(`File > Import > Maven > Existing Maven
Projects`)한 뒤 `RealtimeWorkerApplication`을 Run. 또는 터미널에서:

```
mvn spring-boot:run
```

떠 있는 동안 `http://localhost:8081/status`로 현재 구독 중인 종목 목록을
확인할 수 있어요.

## 검증 안 된 부분 (솔직히 밝혀둡니다)

이 코드는 KIS 공식 예제(Python)를 기준으로 작성했지만, 이 세션은 네트워크가
막혀 있어서 실제 KIS 서버에 붙여서 테스트해보지 못했습니다. 로컬에서 돌려보고
문제가 생기면 로그 그대로 알려주세요. 특히 아래는 미검증입니다:

- 모의투자(`virtual`) 웹소켓 포트(`31000`) — REST 포트(`29443`) 패턴으로 유추한
  값이라 실전(`21000`)만큼 확실하지 않아요.
- 체결 데이터 필드 순서(공식 예제의 `contract_cols` 그대로 옮김) — 실제 응답
  구조가 문서와 다를 가능성은 낮지만 100% 확신은 못 해요.
- PINGPONG 응답 처리 — 로직은 공식 예제 그대로지만 실측은 못 함.
- 연결 끊김 시 자동 재연결 로직은 아직 없음 (v1이라 재시작하면 다시 붙는 정도).

## 앞으로 할 수 있는 것들

- 재연결/헬스체크 로직 보강
- 호가(`H0STASP0`)까지 구독해서 더 풍부한 데이터 활용
- watchlist를 코드 재배포 없이 DB나 API로 동적으로 바꿀 수 있게
