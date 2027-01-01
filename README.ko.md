<div align="center">
  <img src="docs/aurasona/logo.svg" width="64" alt="">
  <h1>Aurasona</h1>
  <p><strong>Spotify와 YouTube Music을 한곳에서 듣는 Android 음악 플레이어</strong></p>
  <p><a href="https://github.com/wjd557-arch/Aurasona/releases">릴리스</a> · <a href="#시작하기">시작하기</a> · <a href="https://github.com/wjd557-arch/Aurasona/issues">문제 신고</a> · <a href="README.md">English</a></p>
</div>

<table>
<tr><th width="33%">홈</th><th width="33%">전체 화면 아트워크</th><th width="33%">가사 미리보기</th></tr>
<tr>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/aurasona/dark.webp"><img src="docs/aurasona/light.webp" width="100%" alt="스피드 다이얼과 미니 플레이어"></picture></td>
<td valign="top"><img src="docs/aurasona/full.webp" width="100%" alt="셔플과 반복 버튼이 있는 Spotify 스타일"></td>
<td valign="top"><img src="docs/aurasona/lyrics.webp" width="100%" alt="가사와 Sonos 출력 기기가 보이는 Apple Music 스타일"></td>
</tr>
</table>

한 서비스만 연결해도 되고, 둘 다 연결해도 됩니다. 홈의 **스피드 다이얼**에서 자주 듣는 앨범을 열거나 연결한 서비스의 곡을 한 번에 검색하세요. 같은 곡을 다른 소스로 듣고 싶다면 **재생 화면**에서 아티스트 이름 아래의 소스 표시를 누르세요.

<details>
<summary>홈 더 보기 · 추천 스테이션, 인기곡, 최근 들은 음악</summary>
<p align="center"><img src="docs/aurasona/stations.webp" width="340" alt="아티스트 라디오와 인기곡, 최근 들은 앨범"></p>
</details>

## 내 취향에 맞게 듣기

- **플레이어 스타일**을 고르세요. Spotify 스타일은 셔플과 반복 버튼을 바로 누를 수 있고, Apple Music 스타일은 재생 중인 가사 한 줄을 보여 줍니다. 어느 소스로 듣든 두 디자인을 모두 쓸 수 있습니다.
- **배경**은 앨범 아트로 화면을 가득 채우거나, 영상이 있는 곡에 한해 Spotify Canvas로 설정할 수 있습니다.
- **재생 소스**의 우선순위를 정하거나 애드온으로 소스를 추가하세요. 무손실 재생 여부는 음원과 소스, 출력 기기에 따라 달라집니다.

<table>
<tr><th width="33%">곡별 소스 변경</th><th width="33%">실시간 가사와 크레딧</th><th width="33%">캐스팅 기기 선택</th></tr>
<tr>
<td valign="top"><img src="docs/aurasona/source.webp" width="100%" alt="곡별 소스 변경"></td>
<td valign="top"><img src="docs/aurasona/synced.webp" width="100%" alt="실시간 가사와 크레딧"></td>
<td valign="top"><img src="docs/aurasona/cast.png" width="100%" alt="캐스팅 기기 선택"></td>
</tr>
<tr><td valign="top">이 곡에만 Spotify · Soloist 또는 YouTube Music을 선택하세요.</td><td valign="top">현재 부르는 부분을 따라가며 앨범 참여 정보를 확인하세요.</td><td valign="top">Google Cast, Sonos, DLNA 기기를 찾고 첫 재생 시 자동 연결을 설정하세요.</td></tr>
</table>

## 시작하기

**휴대폰 시험판 1.12에서 업데이트하기**

시험판은 버전 이름을 비교해 1.0.0을 건너뜁니다. 로컬 백업을 저장한 뒤 릴리스에서 서명된 1.0.0 휴대폰용 APK를 받아 한 번 직접 설치하세요. 내부 버전 코드는 67에서 68로 올라갑니다. 기존 앱과 패키지명 및 서명 키가 같으면 덮어쓸 수 있습니다.

1. **Android 8.0 이상**에서 [릴리스](https://github.com/wjd557-arch/Aurasona/releases)에 휴대폰용 APK가 올라와 있으면 설치하세요. Source code 압축 파일은 개발용입니다. 앱 서명이 달라 업데이트가 안 된다면 기존 앱을 삭제하기 전에 로컬 백업을 저장하세요.
2. YouTube Music에 로그인하거나 Spotify 웹 로그인으로 맞춤 추천을 받아 보세요. 다른 서비스는 나중에 추가할 수 있습니다.
3. 곡을 틀고 아티스트 이름 아래에서 실제 재생 소스를 확인하세요. Spotify 음원으로 직접 들으려면 아래 설정을 진행하세요.

<details>
<summary>ARM64 기기에서 Soloist로 Spotify 재생 설정하기</summary>

Spotify 웹 로그인과 음원 재생 설정은 별도입니다. 먼저 Spotify Premium 이용 상태와 개발자 기능 접근 권한을 확인하세요.

1. Aurasona의 Spotify 설정에서 **Redirect URI**를 복사합니다.
2. [Spotify 개발자 대시보드](https://developer.spotify.com/dashboard)에서 앱을 등록합니다. 복사한 주소를 그대로 추가하고 **Web API**를 선택해 저장합니다.
3. **Client ID**를 Aurasona에 붙여 넣고 계정 접근을 승인합니다. Client Secret은 입력할 필요가 없습니다.
4. [Soloist API 키 발급 페이지](https://developer.spotify.com/dashboard/soloist)에 접근할 수 있다면 별도의 키를 발급받아 Aurasona에 입력하고 기기 등록을 마칩니다.
5. 기기 선택 안내가 나오면 Spotify 앱의 기기 목록에서 **Aurasona**를 선택합니다.

스크린샷, 커밋, 오류 신고에 API 키나 로그인 정보가 포함되지 않도록 주의하세요.

</details>

## 네트워크 스피커로 듣기

휴대폰과 스피커를 같은 네트워크에 연결하세요. **홈** 또는 **재생 화면**에서 기기 아이콘을 누르고 **오디오 출력** 목록에서 DLNA / UPnP 기기를 고르세요. 휴대폰으로 돌아오려면 **이 휴대전화(This phone)**를 선택하세요.

**캐스팅하면 왜 YouTube로 바뀌나요?** Soloist는 휴대폰에서 Spotify 음원을 재생합니다. DLNA로 들으려면 스피커가 직접 열 수 있는 음원이 필요합니다. 그래서 Aurasona가 YouTube Music이나 다른 호환 소스에서 같은 곡을 찾으면 재생 소스가 바뀔 수 있습니다. 일치하는 음원이 없으면 휴대폰에서만 재생될 수 있습니다.

Sonos Era 300 스테레오 페어, Sonos Beam 1세대, FiiO SR11에서 재생을 확인했습니다. 지원하는 오디오 형식은 기기마다 다릅니다.

## 프로젝트 소개

Aurasona는 [BitChord](https://github.com/TeamBitChord/BitChord)를 기반으로 독립적으로 개발하는 Android 음악 앱입니다. 원 프로젝트 개발자와 기여자 여러분께 감사드립니다. [GNU GPL v3 라이선스](LICENSE)와 소스의 저작권 고지를 참고하세요.

Aurasona는 Spotify, YouTube, Google, Apple, Sonos 및 BitChord 팀과 제휴 관계가 없습니다.

---

## 💛 크레딧 및 감사의 말씀

Aurasona는 아래 프로젝트들의 성과물을 바탕으로 독립적으로 유지·관리되는 오픈소스 프로젝트입니다.

| 프로젝트 | 기여 내용 | 라이선스 |
| :--- | :--- | :--- |
| [BitChord](https://github.com/TeamBitChord/BitChord) | 기본 애플리케이션 기반, 핵심 아키텍처, 재생 엔진 및 사용자 인터페이스 | [GPL-3.0](https://github.com/TeamBitChord/BitChord/blob/HEAD/LICENSE) |
| [Square](https://github.com/Lelonio/Square) | 런타임 구성 요소 및 기기 검색을 포함하여 수정·적용된 Spotify Connect 및 Soloist 연동 코드 | [GPL-3.0-or-later](https://github.com/Lelonio/Square/blob/HEAD/LICENSE) |
| [Melo](https://github.com/aarush-io/melo) | 몰입형 플레이어 디자인, 재생 컨트롤 및 청취 경험에 대한 영감 | [GPL-3.0](https://github.com/aarush-io/melo/blob/HEAD/LICENSE) |

각 프로젝트의 원개발자, 메인테이너 및 기여자분들께 진심으로 감사드립니다.

### 서드파티 구성 요소

[제3자 고지 및 라이선스](THIRD_PARTY_NOTICES.md) · [런타임 소스와 빌드 문서](third_party/square-2.14.1/soloist/README.md)

Aurasona는 Soloist 런타임 연동을 포함하여 [Square v2.14.1](https://github.com/Lelonio/Square/tree/v2.14.1)에서 수정·적용된 구성 요소를 포함하고 있습니다.

해당 구성 요소에는 LGPL-2.1-or-later 및 GCC Runtime Library Exception이 적용된 GPL-3.0을 비롯해 각 라이선스에 따라 배포되는 서드파티 라이브러리가 포함되어 있습니다.

업스트림 구현 세부 정보 및 라이선스 관련 내용은 [Square Soloist 런타임 문서](https://github.com/Lelonio/Square/blob/v2.14.1/soloist/README.md)를 참고해 주세요.

Spotify Soloist 자체는 Spotify로부터 별도로 다운로드되며, Spotify의 관련 약관이 적용됩니다.

모든 원저작권은 각 저작권자에게 귀속됩니다.

<p align="center">
  음악을 사랑하는 사람들과 오픈소스 커뮤니티를 위해 ❤️
</p>
