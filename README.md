# Java Gmail API 이메일 발송 실습

화장품 회사의 리드 수집 이후 콜드메일 발송 단계를 실습하기 위한 Java 17 프로젝트입니다. Gmail API로 메일을 보내고, 여러 템플릿과 리드 목록을 JSON 파일 하나에 넣어 배치 발송할 수 있게 구성했습니다.

## API key만으로는 왜 안 되나요?

Gmail 발송은 실제 메일함을 대신 사용해 메일을 보내는 작업입니다. Google API key는 Google Cloud 프로젝트를 식별하는 값일 뿐, `sales@company.com` 같은 발신 계정이 메일 발송 권한을 허용했다는 증명이 아닙니다.

Gmail API 발송에는 OAuth2 권한이 필요하고, 최소 권한 scope는 다음입니다.

```text
https://www.googleapis.com/auth/gmail.send
```

동작 흐름은 이렇습니다.

1. 회사 Google Cloud 프로젝트에서 OAuth client ID/secret을 발급합니다.
2. 발신 계정 사용자가 Google 동의 화면에서 `gmail.send` 권한을 승인합니다.
3. 승인 후 받은 authorization code를 access token과 refresh token으로 교환합니다.
4. 서버는 refresh token을 안전하게 저장합니다.
5. 메일을 보낼 때 refresh token으로 짧게 살아있는 access token을 받아 Gmail API를 호출합니다.

공식 문서:

- [Gmail API 메일 생성/발송](https://developers.google.com/workspace/gmail/api/guides/sending)
- [Gmail API scope 목록](https://developers.google.com/workspace/gmail/api/auth/scopes)
- [Google OAuth2 개요](https://developers.google.com/identity/protocols/oauth2)
- [API key와 OAuth 차이](https://support.google.com/googleapi/answer/6158857)

## 회사 측에 요청할 것

파일럿이라면 아래 구성이 가장 단순합니다.

- Gmail API가 활성화된 Google Cloud 프로젝트
- OAuth consent screen 설정
- OAuth client ID
- OAuth client secret
- Authorized redirect URI
- 실제 발신 계정, 예: `sales@company.com`
- 해당 발신 계정으로 `gmail.send` 권한 승인
- refresh token을 자동화 서버에 안전하게 저장해도 된다는 승인
- 일일 발송량, 발송 시간대, 수신거부 문구, reply-to, 제외 리스트 정책

Google Workspace 전체 운영으로 확장한다면 domain-wide delegation 방식도 검토할 수 있습니다. 이 경우 Google Workspace 관리자의 승인이 필요합니다.

## Maven 빌드

Maven이 설치되어 있으면 아래처럼 빌드합니다.

```bash
mvn test
```

Maven 없이 실행 파일만 컴파일하고 싶다면 main 소스만 `javac`로 컴파일할 수 있습니다. 테스트는 JUnit을 사용하므로 Maven으로 실행하는 것을 권장합니다.

```bash
mkdir -p build/classes
javac -d build/classes $(find src/main/java -name '*.java')
```

## 환경 변수

`.env.example`을 `.env`로 복사한 뒤 값을 채웁니다.

```text
GMAIL_CLIENT_ID=your-oauth-client-id.apps.googleusercontent.com
GMAIL_CLIENT_SECRET=your-oauth-client-secret
GMAIL_REDIRECT_URI=http://localhost:3000/oauth2callback
GMAIL_REFRESH_TOKEN=your-refresh-token
GMAIL_FROM=sales@company.com
```

## OAuth 인증

동의 URL 생성:

```bash
java -cp build/classes com.leads.gmail.cli.GenerateAuthUrl
```

브라우저에서 URL을 열고 발신 계정으로 승인한 뒤, redirect URL의 `code` 값을 복사합니다.

토큰 교환:

```bash
java -cp build/classes com.leads.gmail.cli.ExchangeCode "PASTE_CODE_HERE"
```

출력된 `refresh_token`을 `.env`의 `GMAIL_REFRESH_TOKEN`에 저장합니다.

## JSON 배치 발송

드라이런으로 실제 발송 없이 MIME 내용을 확인합니다.

```bash
java -cp build/classes com.leads.gmail.cli.SendEmailBatch examples/campaign.json --dry-run
```

실제 발송:

```bash
java -cp build/classes com.leads.gmail.cli.SendEmailBatch examples/campaign.json
```

## 추천 JSON 구조

여러 템플릿을 배열로 묶습니다. 예를 들어 한국어 템플릿, 영어 템플릿을 같은 파일에 넣으면 배열 순서대로 모든 메일을 보냅니다.

```json
[
  {
    "name": "korean-outreach",
    "defaults": {
      "from": "sales@cosmetics.example",
      "subject": "{{brandName}} 담당자님, 입점 제안 관련해 짧게 문의드립니다",
      "text": "안녕하세요 {{contactName}}님,\n\n{{brandName}} 제품 라인업을 보고 연락드렸습니다."
    },
    "recipients": [
      {
        "to": "buyer@example.com",
        "variables": {
          "contactName": "김지민",
          "brandName": "Glow Lab"
        }
      }
    ]
  },
  {
    "name": "english-outreach",
    "defaults": {
      "from": "sales@cosmetics.example",
      "subject": "Quick question about {{brandName}}",
      "text": "Hi {{contactName}},\n\nI came across {{brandName}} and wanted to reach out."
    },
    "recipients": [
      {
        "to": "global-buyer@example.com",
        "variables": {
          "contactName": "Mina",
          "brandName": "Lumiere Beauty"
        }
      }
    ]
  }
]
```

`{{variableName}}` 형태의 변수가 리드별 값으로 치환됩니다. 변수가 누락되면 드라이런에서 그대로 보이므로 발송 전 점검하기 좋습니다.

개별 메일을 완전히 따로 작성하고 싶으면 `messages` 배열도 지원합니다.

```json
[
  {
    "name": "manual-messages",
    "messages": [
      {
        "from": "sales@cosmetics.example",
        "to": "lead@example.com",
        "subject": "개별 제목",
        "text": "개별 본문"
      }
    ]
  }
]
```
