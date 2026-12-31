# SimpleArmorStand

Paper 26.4.1용 갑옷 거치대 편의 플러그인. 별도 클라이언트 모드나 리소스팩이 필요 없습니다.

A server-side Paper plugin for visible armor stand arms, pose cycling, redstone-controlled poses, independent hand equipment, and reversible miniature stands.

## 설치 / Install

- **Paper 26.4.1** (build 94-beta 기준), **Java 25**
- [SimpleArmorStand-1.0.2.jar](https://github.com/pc1412/SimpleArmorStand/releases/download/v1.0.2/SimpleArmorStand-1.0.2.jar)를 서버의 `plugins/`에 놓고 서버를 재시작합니다.
- 새로 아이템으로 배치한 거치대(플레이어 또는 디스펜서)에만 팔이 생깁니다. 기존 거치대와 명령어/플러그인 소환 거치대는 자동으로 변경하지 않습니다. 투명·마커·무적 거치대는 기본적으로 제외합니다.
- **1.0.0에서 반드시 업그레이드하세요.** 서버를 종료하고 월드를 백업한 뒤 이전 JAR를 제거하십시오. 1.0.0에서 이미 변경된 엔티티는 자동 복구하거나 자동 등록하지 않습니다. 기존 거치대를 다시 배치할 때에만 새 관리 대상으로 등록됩니다.
- 서버 전용 플러그인입니다. Fabric 모드나 클라이언트 JAR가 아닙니다.

## 사용 방법 / Controls

| 조작 | 기능 |
|---|---|
| 일반 설치 | 양팔 표시 |
| 웅크리기 + 우클릭 | 관리 대상 거치대에서 13개의 자세를 순환 |
| 아이템을 들고 거치대 기준 오른쪽 클릭 | 오른손에 아이템 1개 장착 |
| 아이템을 들고 거치대 기준 왼쪽 클릭 | 왼손에 아이템 1개 장착 |
| 빈손으로 몸통 중앙 높이의 좌/우 가장자리 클릭 | 해당 손 아이템 회수 |
| 갑옷을 들고 우클릭, 이름표 사용, 몸통 중앙 클릭 | 바닐라 조작 유지 |
| 레드스톤 신호 | 아래 표의 신호 세기에 맞는 자세 |

왼쪽/오른쪽은 플레이어가 아니라 **거치대 자신의 방향**입니다. 두 팔은 엔티티의 클릭 판정 범위를 벗어나기 때문에 팔 바깥보다는 몸통 좌우 가장자리를 클릭하세요. 이미 아이템이 있는 손은 플레이어가 아이템을 한 개 들었을 때만 교체할 수 있습니다. 여러 개 든 상태라면 먼저 회수하세요.

Mini stands support the same gestures. Pose selection blends over two server ticks by default, using the shortest wrapped delta on each Euler axis. Redstone takes priority while the stand is powered; the falling edge returns the stand to its default pose. Custom manual poses are preserved when initially loaded without power.

## 제작 / Crafting

무형 조합: 2×2 제작창 또는 작업대.

| 입력 1 | 입력 2 | 결과 |
|---|---|---|
| 일반 갑옷 거치대 | 뒤틀린 버섯 (Warped Fungus) | 미니 갑옷 거치대 |
| 미니 갑옷 거치대 | 진홍빛 버섯 (Crimson Fungus) | 일반 갑옷 거치대 |

미니 아이템은 PDC 식별자와 Paper의 ArmorStandMeta를 함께 사용합니다. 설치 시 반 크기의 거치대가 되며, 정상적인 생존 모드 파괴로 거치대 아이템이 드롭될 때 미니 아이템으로 복원됩니다. 화재·폭발·크리에이티브 파괴 등 바닐라에서 본체 아이템을 드롭하지 않는 경우에는 추가 아이템을 생성하지 않습니다.

제작법은 정확한 기본 아이템 메타데이터를 비교하므로, 이름표/모루 등으로 사용자 지정한 거치대의 커스텀 데이터를 실수로 지우지 않습니다. 그런 변형 아이템은 자동 변환 제작법의 대상이 아닙니다.

## 레드스톤 / Redstone

거치대 발밑 또는 발 위치의 신호를 읽습니다. 모든 값은 최대 신호 15를 기준으로 합니다.

| Power | Pose |
|---:|---|
| 0–1 | Relaxed |
| 2 | Neutral |
| 3 | At attention |
| 4 | Guard |
| 5 | Raised weapon |
| 6 | Honor |
| 7 | Welcome |
| 8 | Salute |
| 9 | Lunge |
| 10 | Reaching |
| 11 | High step left |
| 12 | High step right |
| 13–15 | Victory |

13가지 자세는 자체 제작한 Java 모델용 각도 프리셋입니다. 신호-자세 번호와 조작 방식은 Bedrock 방식과 비슷하지만 게임의 애니메이션 자산이나 회전값을 복제하지 않으며 시각적으로 완전히 같지는 않습니다. 1.0.2에서는 두 하이 스텝 자세의 팔을 넓게 펼친 독자적인 대칭 디자인으로 개선했습니다.

자세 전환은 기본 2틱(20 TPS 기준 약 100ms) 동안 최단 각도 경로로 보간합니다. 전원 또는 우클릭으로 새 목표가 선택되면 현재 자세에서 이어집니다. 일반 로드 시 저장되어 있던 외형은 유지하고, 명시적으로 요청된 전환 중 언로드/종료된 경우만 다시 이어서 완료합니다.

## 설정 / Configuration

`plugins/SimpleArmorStand/config.yml`:

```yaml
ignore-invulnerable: true
manual-poses: true
dual-hands: true
pose-transition-ticks: 2 # 0 = 즉시 전환, 최대 20틱
redstone:
  enabled: true
  check-interval-ticks: 1
```

`plugins/SimpleArmorStand/poses.yml`에서 0~12번 자세를 각각 수정할 수 있습니다. 머리, 몸통, 양팔, 양다리의 각 값을 Java 모델의 로컬 XYZ 각도(도 단위, -360~360)로 설정하세요. 누락되거나 잘못된 자세는 기본값으로 대체됩니다. 서버 재시작 뒤 새 자세 선택 시 적용하며 기존 거치대를 일괄 변경하지 않습니다. 설정 파일을 삭제하면 다음 시작 시 기본 파일이 다시 생성됩니다.

`simplearmorstand.use` 권한(기본 true)은 커스텀 자세·손 조작에 적용됩니다. 바닐라 장비 처리는 그대로 유지합니다. 배치 보호·타 플러그인의 상호작용 이벤트 취소·장비 잠금은 존중하도록 구현했습니다. 플러그인은 타인의 취소를 우회하지 않으며, 별도의 소유권 시스템을 추가하지 않습니다.

## 빌드 / Build

JDK 25, Maven 3.9 이상:

```sh
mvn clean package
```

결과: `target/SimpleArmorStand-1.0.2.jar`.

공식 Paper 26.4.1 build 94 배포본이 준비된 서버 디렉터리의 라이브러리로 빌드하는 대안도 제공합니다.

```sh
python3 scripts/build-paper.py /path/to/prepared-paper-server /path/to/annotations-26.0.2.jar
```

결과: `build/SimpleArmorStand-1.0.2.jar`. `JAVA_HOME`으로 JDK 25를 지정할 수 있습니다. Paper 또는 Minecraft 바이너리와 의존 라이브러리는 플러그인에 포함하지 않습니다.

자세한 설계는 [docs/DESIGN.md](docs/DESIGN.md), 검증용 코드는 [validation/](validation/)에서 확인하세요. 검증용 서버/클라이언트 플러그인은 실운영 환경에 설치하지 마세요.

## License

저장소 공개와 별도로 라이선스는 아직 지정하지 않았습니다. 추가 사용·재배포 조건은 저장소 소유자의 결정을 따릅니다.

Not affiliated with Mojang, Microsoft, or PaperMC.
