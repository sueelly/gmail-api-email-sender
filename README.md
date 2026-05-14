# Java Gmail API 이메일 발송 실습

화장품 회사의 리드 수집 이후 콜드메일 발송 단계를 실습하기 위한 Java 17 프로젝트입니다. Gmail API로 메일을 보내고, 여러 템플릿과 리드 목록을 JSON 파일 하나에 넣어 배치 발송할 수 있게 구성했습니다.

## API key만으로는 왜 안 되나요?

Gmail 발송은 실제 메일함을 대신 사용해 메일을 보내는 작업입니다. Google API key는 Google Cloud 프로젝트를 식별하는 값일 뿐, `sales@company.com` 같은 발신 계정이 메일 발송 권한을 허용했다는 증명이 아닙니다.

Gmail API 발송에는 OAuth2 권한이 필요하고, 최소 권한 scope는 다음입니다.

```text
https://www.googleapis.com/auth/gmail.send
```

즉 회사에서 "Gmail API key를 제공하겠다"고 말한 경우, 그 값이 단순 API key인지, OAuth client 정보인지, domain-wide delegation이 설정된 서비스 계정 인증 정보인지 확인해야 합니다.

## 실제 메일 발송 흐름

메일 전송 자체는 인증 방식과 무관하게 같은 Gmail API 흐름을 따릅니다.

1. JSON 파일에서 템플릿과 리드 정보를 읽습니다.
2. `{{brandName}}`, `{{contactName}}` 같은 변수를 리드별 값으로 치환합니다.
3. `From`, `To`, `Subject`, `Body`를 포함한 MIME 메시지를 만듭니다.
4. MIME 메시지를 base64URL 문자열로 인코딩합니다.
5. Gmail API `users.messages.send`를 호출하면서 `raw` 필드에 인코딩된 메시지를 넣습니다.
6. Gmail이 지정된 발신 계정의 보낸편지함 기준으로 메일을 발송합니다.

이때 5번 API 호출에는 API key가 아니라 `gmail.send` 권한이 들어있는 OAuth access token이 필요합니다.

공식 문서:

- [Gmail API 메일 생성/발송](https://developers.google.com/workspace/gmail/api/guides/sending)
- [Gmail API scope 목록](https://developers.google.com/workspace/gmail/api/auth/scopes)
- [Google OAuth2 Web Server Flow](https://developers.google.com/identity/protocols/oauth2/web-server)
- [API key와 OAuth 차이](https://support.google.com/googleapi/answer/6158857)
- [Google Workspace domain-wide delegation](https://support.google.com/a/answer/162106)
- [Domain-wide delegation best practices](https://support.google.com/a/answer/14437356)

## 인증 방식 1: 일반 OAuth

일반 OAuth는 단일 발신 계정 파일럿에 적합합니다. 회사 담당자가 Google 동의 화면에서 `gmail.send` 권한을 한 번 승인하고, 이후 서버는 refresh token으로 access token을 갱신하면서 발송합니다.

### 동작 흐름

1. 회사가 Google Cloud 프로젝트에서 Gmail API를 활성화합니다.
2. 회사가 OAuth consent screen을 설정합니다.
3. 회사가 OAuth client ID/client secret을 발급합니다.
4. 회사가 authorized redirect URI를 등록합니다.
5. 우리가 OAuth 인증 URL을 생성합니다.
6. 회사 담당자가 자기 브라우저에서 인증 URL을 열고 발신 계정으로 로그인합니다.
7. 회사 담당자가 `gmail.send` 권한 동의 버튼을 누릅니다.
8. Google이 redirect URI로 authorization code를 전달합니다.
9. code를 access token과 refresh token으로 교환합니다.
10. 서버는 refresh token을 안전하게 저장합니다.
11. 발송 시 refresh token으로 access token을 발급받아 Gmail API를 호출합니다.

담당자가 우리 옆에 있을 필요는 없습니다. 우리가 인증 URL을 전달하면 회사 담당자가 원격에서 직접 열어 승인할 수 있습니다. 운영형 서비스라면 redirect URI를 우리 서버의 callback endpoint로 두어 code 수신과 token 저장을 자동화합니다.

### 회사 측에서 해줘야 하는 일

- Gmail API가 활성화된 Google Cloud 프로젝트
- OAuth consent screen 설정
- OAuth client 생성
- authorized redirect URI 등록
- 발신 계정 담당자가 인증 URL을 열어 `gmail.send` 권한 승인
- refresh token을 자동화 서버에 안전하게 저장해도 된다는 보안 승인

### 회사 측에서 전달해야 하는 정보

```text
OAuth client ID
OAuth client secret
Authorized redirect URI
발신 계정 주소, 예: sales@company.com
테스트 유저 제한이 있다면 테스트 유저로 추가할 계정
발송 정책: 일일 발송량, 발송 시간대, reply-to, 수신거부 문구, 제외 리스트
```

일반 OAuth 방식에서는 회사 계정 비밀번호를 공유하지 않습니다. 회사 담당자는 Google 동의 화면에서 직접 승인만 하면 됩니다.

## 인증 방식 2: Domain-wide Delegation

Domain-wide delegation은 Google Workspace 운영 환경에 적합합니다. 회사 Workspace super admin이 서비스 계정에 `gmail.send` 권한을 위임하면, 서버는 사용자별 동의 화면 없이 지정된 발신 계정을 impersonate해서 메일을 보낼 수 있습니다.

### 동작 흐름

1. 회사가 Google Cloud 프로젝트에서 Gmail API를 활성화합니다.
2. 회사가 서비스 계정을 생성합니다.
3. 회사가 서비스 계정에 domain-wide delegation을 활성화합니다.
4. 회사 Workspace super admin이 Admin Console에서 서비스 계정 Client ID를 등록합니다.
5. OAuth scope로 `https://www.googleapis.com/auth/gmail.send`만 승인합니다.
6. 서버는 서비스 계정 인증 정보로 Google access token을 발급받습니다.
7. 서버는 발송 시 `sales@company.com` 같은 발신 계정을 impersonate합니다.
8. Gmail API `users.messages.send`를 호출해 메일을 발송합니다.

이 방식에서는 개별 발신 계정 사용자가 동의 화면을 누르지 않습니다. 대신 Workspace 관리자가 Admin Console에서 앱 권한을 부여하고 관리합니다.

### 회사 측에서 해줘야 하는 일

- Gmail API가 활성화된 Google Cloud 프로젝트 준비
- 서비스 계정 생성
- 서비스 계정에 domain-wide delegation 활성화
- 서비스 계정의 Client ID 확인
- Google Admin Console에서 Domain-wide Delegation에 Client ID 등록
- OAuth scope는 아래 하나만 승인

```text
https://www.googleapis.com/auth/gmail.send
```

- 발신에 사용할 계정 지정, 예: `sales@company.com`
- 서비스 계정 인증 정보를 안전한 방식으로 전달하거나 회사 Secret Manager/서버 환경에 등록

### 회사 측에서 전달해야 하는 정보

```text
서비스 계정 client_email
서비스 계정 client_id
서비스 계정 인증 JSON 또는 회사 Secret Manager 접근 방식
발신 계정 주소, 예: sales@company.com
승인된 OAuth scope: https://www.googleapis.com/auth/gmail.send
발송 정책: 일일 발송량, 발송 시간대, reply-to, 수신거부 문구, 제외 리스트
```

서비스 계정 인증 JSON은 API key가 아니라 private key가 포함된 서버용 비밀 정보입니다. 이메일이나 메신저로 평문 전달하지 말고, Secret Manager, 1Password, Vault 등 안전한 채널로 전달하는 것이 좋습니다.

### 일반 OAuth와 DWD 비교

| 구분 | 일반 OAuth | Domain-wide delegation |
|---|---|---|
| 승인 주체 | 발신 계정 사용자 | Workspace super admin |
| 동의 화면 | 있음, 최소 1회 | 없음 |
| 우리가 받는 정보 | OAuth client ID/secret, refresh token | 서비스 계정 인증 정보, 발신 계정 |
| 회사 계정 비밀번호 | 불필요 | 불필요 |
| 적합한 상황 | 파일럿, 단일 발신 계정 | 운영, 여러 발신 계정, 관리자 통제 |
| 권한 철회 | 사용자 또는 관리자 권한 철회 | Admin Console에서 client/scope 제거 |

## 회사에 보낼 확인 메시지

```text
Gmail 발송 연동 관련해서 확인드립니다.

Google 공식 문서 기준으로 Gmail API 발송은 단순 API key만으로는 불가능합니다. API key는 Google Cloud 프로젝트 식별용이며, 특정 Gmail/Workspace 계정에서 메일을 보낼 권한을 부여하지 않습니다. Gmail 발송에는 https://www.googleapis.com/auth/gmail.send OAuth 권한이 필요합니다.

연동 방식은 두 가지 중 하나로 진행해야 합니다.

1. 일반 OAuth 방식
회사 발신 계정 담당자가 저희가 제공하는 Google 인증 URL을 직접 열고 gmail.send 권한을 한 번 승인합니다. 승인 후 발급되는 refresh token을 저장해 이후 자동 발송에 사용합니다. 이 방식은 파일럿이나 단일 발신 계정 테스트에 적합합니다.

2. Domain-wide delegation 방식
회사 Google Workspace 관리자가 서비스 계정에 gmail.send scope를 위임합니다. 이 경우 개별 사용자의 동의 화면 없이, 저희 서버가 서비스 계정 인증 정보를 사용해 지정된 발신 계정으로 메일을 보낼 수 있습니다. 운영 환경이나 여러 발신 계정을 다룰 때 적합합니다.

따라서 전달 예정인 "Gmail API key"가 단순 API key인지, OAuth client 정보인지, domain-wide delegation이 설정된 서비스 계정 인증 정보인지 확인 부탁드립니다.

운영 연동을 원하시면 다음 정보가 필요합니다.
- 서비스 계정 client_email
- 서비스 계정 client_id
- domain-wide delegation에서 승인된 scope: https://www.googleapis.com/auth/gmail.send
- 발신 계정 주소: 예) sales@company.com
- 서비스 계정 인증 JSON 또는 회사 Secret Manager 접근 방식
- 발송 정책: 일일 발송량, 발송 시간대, reply-to, 수신거부 문구, 제외 리스트

두 방식 모두 회사 계정 비밀번호는 필요하지 않습니다.
```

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
