# SimpleArmorStand

Paper 26.4.1용 갑옷 거치대 편의 플러그인. 별도 클라이언트 모드나 리소스팩이 필요 없습니다.

A server-side Paper plugin for visible armor stand arms, pose cycling, redstone-controlled poses, independent hand equipment, and reversible miniature and jumbo stands.

## 설치 / Install

- **Paper 26.4.1** (build 94-beta 기준), **Java 25**
- [SimpleArmorStand-1.1.0.jar](https://github.com/pc1412/SimpleArmorStand/releases/download/v1.1.0/SimpleArmorStand-1.1.0.jar)를 서버의 `plugins/`에 놓고 서버를 재시작합니다.
- 새로 아이템으로 배치한 거치대(플레이어 또는 일반·미니 디스펜서 배치)에만 팔이 생깁니다. 기존 거치대와 명령어/플러그인 소환 거치대는 자동으로 변경하지 않습니다. 투명·마커·무적 거치대는 기본적으로 제외합니다.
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

Mini and jumbo stands support the same gestures. Pose selection blends over two server ticks by default, using the shortest wrapped delta on each Euler axis. Redstone takes priority while the stand is powered; the falling edge returns the stand to its default pose. Custom manual poses are preserved when initially loaded without power.

## WorldGuard (optional)

WorldGuard 7 + WorldEdit가 설치되어 있으면 자동 연동합니다. 없어도 정상 동작합니다.
보호 검사는 플레이어 위치가 아닌 **갑옷 거치대의 실제 위치** 기준입니다. 점보의 커스텀 설치와 조작은 2×2×4 공간 전체를 검사합니다. WorldGuard가 계산한 BUILD/INTERACT 및 커스텀 플래그, 우선순위, 부모 지역, 그룹 및 바이패스 권한을 존중합니다. 다른 보호 플러그인의 취소도 계속 적용됩니다.

```text
/rg flag <region> armorStandUse deny
/rg flag <region> armorStandUse allow
/rg flag <region> armorStandUse
```

- `deny`: SimpleArmorStand의 자세 변경 및 양손 아이템 조작을 제한합니다.
- `allow`: 커스텀 제한을 해제하되, 기본 BUILD/INTERACT 보호나 다른 플러그인의 취소를 우회하지 않습니다.
- 값 없이 실행: 해당 지역의 커스텀 설정 제거. WorldGuard가 설치되었지만 연동에 실패하면 커스텀 플레이어 조작은 안전하게 거부됩니다.
- 레드스톤은 플레이어 조작이 아니므로 이 플래그의 적용 대상이 아닙니다. 기존 레드스톤 동작은 유지합니다.

## 제작 / Crafting

무형 조합: 2×2 제작창 또는 작업대.

| 입력 1 | 입력 2 | 결과 |
|---|---|---|
| 일반 갑옷 거치대 | 뒤틀린 버섯 (Warped Fungus) | 미니 갑옷 거치대 |
| 미니 갑옷 거치대 | 빨간 버섯 (Red Mushroom) | 일반 갑옷 거치대 |
| 일반 갑옷 거치대 | 진홍빛 버섯 (Crimson Fungus) | 점보 갑옷 거치대 |
| 점보 갑옷 거치대 | 빨간 버섯 (Red Mushroom) | 일반 갑옷 거치대 |

1.0.x의 미니 복원 레시피는 1.1.0부터 빨간 버섯으로 변경됩니다. 기존 미니 아이템은 그대로 호환됩니다. 크기 변경은 아이템 제작으로만 이루어지며, 배치된 거치대에 버섯을 먹이는 기능은 없습니다.

점보는 실제 네이티브 갑옷 거치대 하나의 크기 속성(Scale)을 2.0으로 지정합니다. 바닥 2×2칸과 위쪽 4칸의 설치 공간을 확보하고, 네 칸 중 북서쪽(-X, -Z) 바닥 블록을 클릭하면 네 칸의 가운데에 배치됩니다. 바닥 지지·장애물·엔티티·월드 경계·WorldGuard 보호를 확인하고 실패하면 설치하지 않습니다. 점보의 디스펜서 설치는 플레이어 권한으로 확장 영역을 검사할 수 없어 거부합니다. 일반·미니 디스펜서 설치는 이전과 같습니다.

미니 아이템은 PDC 식별자와 Paper의 ArmorStandMeta를 함께 사용합니다. 설치 시 반 크기의 거치대가 되며, 점보도 별도의 PDC와 2배 크기 속성을 사용합니다. 정상적인 생존 모드 파괴로 거치대 아이템이 드롭될 때 원래 미니 또는 점보 아이템으로 복원됩니다. 화재·폭발·크리에이티브 파괴 등 바닐라에서 본체 아이템을 드롭하지 않는 경우에는 추가 아이템을 생성하지 않습니다.

제작법은 정확한 기본 아이템 메타데이터를 비교하므로, 이름표/모루 등으로 사용자 지정한 거치대의 커스텀 데이터를 실수로 지우지 않습니다. 그런 변형 아이템은 자동 변환 제작법의 대상이 아닙니다.

## 레드스톤 / Redstone

거치대 발밑 또는 발 위치의 신호를 읽습니다. 점보는 네 발밑 위치에서 읽은 가장 높은 신호를 사용합니다. 신호가 해제되면 기본 자세로 되돌아갑니다. 모든 값은 최대 신호 15를 기준으로 합니다.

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

`plugins/SimpleArmorStand/poses.yml`에서 0~12번 자세를 각각 수정할 수 있습니다. 머리, 몸통, 양팔, 양다리의 각 값을 Java 모델의 로컬 XYZ 각도(기본 도 단위, -360~360)로 설정하세요. 1.0.3에서는 `angle-unit: radians`(전체) 또는 개별 자세에 `unit: radians`를 추가하여 라디안(-2π~2π, 반올림된 한 바퀴 포함)으로 입력할 수도 있습니다. 1.0.2의 기존 파일은 별도 변경 없이 도 단위로 처리됩니다. 누락되거나 잘못된 자세는 기본값으로 대체됩니다. 서버 재시작 뒤 새 자세 선택 시 적용하며 기존 거치대를 일괄 변경하지 않습니다. 설정 파일을 삭제하면 다음 시작 시 기본 파일이 다시 생성됩니다.

`simplearmorstand.use` 권한(기본 true)은 커스텀 자세·손 조작에 적용됩니다. 바닐라 장비 처리는 그대로 유지합니다. 배치 보호·타 플러그인의 상호작용 이벤트 취소·장비 잠금은 존중하도록 구현했습니다. 플러그인은 타인의 취소를 우회하지 않으며, 별도의 소유권 시스템을 추가하지 않습니다.

## 빌드 / Build

JDK 25, Maven 3.9 이상:

```sh
mvn clean package
```

결과: `target/SimpleArmorStand-1.1.0.jar`.

공식 Paper 26.4.1 build 94 배포본이 준비된 서버 디렉터리의 라이브러리로 빌드하는 대안도 제공합니다.

```sh
python3 scripts/build-paper.py /path/to/prepared-paper-server /path/to/annotations-26.0.2.jar /path/to/worldguard.jar /path/to/worldedit.jar
```

결과: `build/SimpleArmorStand-1.1.0.jar`. `JAVA_HOME`으로 JDK 25를 지정할 수 있습니다. Paper, Minecraft, WorldGuard, WorldEdit 바이너리와 의존 라이브러리는 플러그인에 포함하지 않습니다. Maven 빌드에서는 WorldGuard 7.0.22 및 해당 버전의 WorldEdit 7.4.6 API를 provided 범위로 사용하며, 실제 26.4.1 서버 연동 검증에는 WorldEdit 7.4.7-beta-01을 사용했습니다.

자세한 설계는 [docs/DESIGN.md](docs/DESIGN.md), 검증용 코드는 [validation/](validation/)에서 확인하세요. 검증용 서버/클라이언트 플러그인은 실운영 환경에 설치하지 마세요.

## References

- [Kurasava/Bedrock-Armor-Stands](https://github.com/Kurasava/Bedrock-Armor-Stands/tree/master) — reviewed for the legacy `armorStandUse` flag, Java Euler-angle representation, and integration design. The source branch has 16 entries and a different indexing scheme; it does not replace this plugin's 13 presets. No source code or pose table was copied.
- [WorldGuard protection queries](https://worldguard.enginehub.org/en/latest/developer/regions/protection-query/) — official API used by the independent optional region adapter.

## License

SimpleArmorStand의 자체 제작 소스 코드와 공식 배포 바이너리(v1.1.0 포함)는 [MIT License](LICENSE)를 따릅니다. 외부 API와 라이브러리의 라이선스는 각 프로젝트의 기존 조건을 따릅니다.

Original SimpleArmorStand source code and official plugin binaries (including v1.1.0) are licensed under the [MIT License](LICENSE). Third-party APIs and libraries retain their respective licenses.

Not affiliated with Mojang, Microsoft, or PaperMC.
