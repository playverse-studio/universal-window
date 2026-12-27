# Universal Window

화면을 JSON으로 만들고 Swing처럼 여러 창을 띄우는 Fabric 모드 (Minecraft 1.21.1, 클라이언트 전용)

![예시 창](docs/screenshot.png)

- 창을 옮기고, 크기를 바꾸고, 최소화하고, 최대화할 수 있습니다. 여러 개를 동시에 띄울 수 있습니다.
- 버튼, 입력칸 같은 화면 구성은 리소스팩 JSON에 있어서 코드를 고치지 않고 바꿀 수 있습니다.
- `F3+T`를 누르면 열려 있는 창에 바로 적용되고, 입력하던 값은 남습니다.
- [ModernUI](https://github.com/playverse-studio/ModernUI-MC)와 Fabric Language Kotlin이 필요합니다.

## 창 만들기

`assets/<네임스페이스>/window/<이름>.json`

```json
{
  "title": "워프",
  "content": {
    "type": "column",
    "children": [
      { "type": "label", "text": "어디로 갈까요?" },
      { "id": "place", "type": "combo_box", "items": ["spawn", "shop"] },
      {
        "type": "row",
        "children": [
          { "type": "spacer" },
          { "type": "button", "text": "이동", "on_click": [{ "type": "command", "command": "warp {place}" }, { "type": "close" }] },
          { "type": "button", "text": "취소", "on_click": { "type": "close" } }
        ]
      }
    ]
  }
}
```

`/window <네임스페이스>:<이름>`으로 열어 봅니다. 모든 위젯은 `/window universal_window:demo`에서 볼 수 있습니다.

파일이 없거나 잘못됐으면 창에 이유가 나옵니다. 쓰이지 않는 항목은 오타일 수 있으므로 로그에 경고를 남깁니다.

### 창 항목

| 항목 | 설명 | 기본값 |
|---|---|---|
| `title` | 제목 | 창 ID |
| `content` | 창에 넣을 위젯 하나 | 필수 |
| `width`, `height` | 크기 | 내용에 맞춤 |
| `style` | 모양. `swing`, `material`(어두운 파랑), `material_light`(밝은 파랑). [스타일](#스타일) 참고 | `swing` |
| `padding` | 안쪽 여백 | `10`, Material은 `16` |
| `modal` | 닫을 때까지 다른 창을 못 쓰게 함 | `false` |
| `multiple` | 같은 창을 여러 개 띄울 수 있음. 아니면 이미 열린 창을 앞으로 가져옴 | `false` |
| `resizable`, `closable` | 크기 조절, 닫기 가능 | `true` |
| `minimizable`, `maximizable` | 최소화, 최대화 버튼 | 모달이 아니면, 크기 조절이 되면 `true` |

크기 단위는 모두 dp입니다. GUI 배율 2에서 1dp가 화면 1픽셀입니다.

`Esc`는 맨 앞 창을 닫습니다. `closable`이 `false`인 창은 코드나 `close` 동작으로만 닫힙니다.

### 배치

| `type` | Swing | 항목 |
|---|---|---|
| `column`, `row` | `BoxLayout` | `children` |
| `grid` | `GridLayout` | `children`, `columns`(기본 2), `stretch`: 남는 폭을 나눠 가질 열 번호 (기본 전부) |
| `border` | `BorderLayout` | `north`, `south`, `west`, `east`, `center` |
| `flow` | `FlowLayout` | `children`. 폭이 모자라면 다음 줄로 넘어감 |
| `group` | `TitledBorder` | `title`, `children` |
| `tabs` | `JTabbedPane` | `children`. 각각 `title`을 가짐, `value`: 처음 보여줄 탭 번호 |
| `scroll` | `JScrollPane` | `children` |
| `panel` | `CardLayout` | 처음에는 비어 있고, 코드에서 `setContent`로 채움 |

`gap`(위젯 사이, 기본 6)과 `padding`을 쓸 수 있습니다. `tabs`는 제외입니다.

### 위젯

| `type` | 항목 | 값 |
|---|---|---|
| `label` | `text`, `color`, `size`, `background`: 둥근 배경색, `max_lines`: 넘으면 `…`로 줄임 | |
| `button` | `text`, `color`, `size`, `default`: 입력칸에서 Enter를 누르면 눌림, `variant`: Material 스타일에서 `filled`, `tonal`, `outlined`, `text` | |
| `check_box` | `text`, `value` | `Boolean` |
| `switch` | `text`, `value`. `swing` 스타일에서는 체크 박스로 보임 | `Boolean` |
| `radio_group` | `items`, `value`, `horizontal` | `String` |
| `text_field`, `password_field` | `value`, `hint`, `max_length` | `String` |
| `text_area` | `value`, `hint`, `max_length`, `rows`(기본 4) | `String` |
| `combo_box`, `list` | `items`, `value` | `String` |
| `slider` | `min`, `max`(기본 100), `value` | `Int` |
| `progress_bar` | `min`, `max`(기본 100), `value`, `show_text` | `Int` |
| `image` | `texture`: `minecraft:item/diamond.png`처럼 `textures` 아래 경로 | |
| `texture` | 코드로 그리는 GPU 텍스처. [텍스처 창](#텍스처-창) 참고 | |
| `separator`, `spacer` | 구분선, 빈 공간 | |

`items`에는 문자열이나 `{ "value": "easy", "text": "쉬움" }`을 넣습니다.

글자는 `"확인"`이나 `{ "translate": "gui.ok" }`처럼 씁니다. 색은 `#RRGGBB`, `#AARRGGBB`나 스타일의 색 이름입니다.

### 공통 항목

| 항목 | 설명 |
|---|---|
| `id` | 코드와 `{id}`에서 쓸 이름 |
| `width`, `height` | 크기 |
| `weight` | `column`, `row`에서 남는 공간을 나눠 갖는 비율 |
| `align` | `column`, `row`에서 `start`, `center`, `end`, `fill` |
| `enabled`, `visible`, `tooltip` | 사용 가능, 표시, 마우스를 올리면 나오는 설명 |
| `on_click`, `on_change` | 누르거나 값을 바꿨을 때 할 동작. 배열이면 순서대로 |

### 동작

| `type` | 설명 |
|---|---|
| `close` | 이 창 닫기 |
| `open` | `window`에 적은 창 열기 |
| `command` | 플레이어가 `command` 실행 |
| `message` | `title`, `text`로 알림창 띄우기 |

`command`와 `message`의 `text`에서 `{id}`는 그 위젯의 값으로 바뀝니다.

### 스타일

![Material 스타일](docs/material.png)

창 항목에 `"style": "material"`을 넣으면 Material 3 모양이 됩니다. 위젯과 코드는 그대로 두고 모양만 바뀝니다. 선택창과 확인창은 먼저 열려 있던 창의 스타일을 따릅니다.

색은 리소스팩에서 바꿀 색만 적으면 됩니다.

| 파일 | 스타일 |
|---|---|
| [`assets/universal_window/theme.json`](src/client/resources/assets/universal_window/theme.json) | `swing` |
| [`assets/universal_window/theme/material.json`](src/client/resources/assets/universal_window/theme/material.json) | `material` |
| [`assets/universal_window/theme/material_light.json`](src/client/resources/assets/universal_window/theme/material_light.json) | `material_light` |

`assets/universal_window/theme/<이름>.json`에 모든 색을 적으면 그 이름의 Material 스타일이 새로 생깁니다. `panel`, `text`, `accent` 같은 Swing 색 이름은 Material에서도 쓸 수 있습니다.

## API

`register`는 모드 초기화 때 한 번 부릅니다. JSON이나 명령어로 연 창에도 적용됩니다.

```kotlin
val SHOP = ResourceLocation.fromNamespaceAndPath("my_mod", "shop")

Windows.register(SHOP) { window ->
    window.setItems("item", listOf("사과", "빵"))
    window.onChange("count") { window.setText("price", "${(it as Int) * 10}원") }
    window.onClick("buy") {
        Dialogs.confirm("구매", "${window["item"]}을(를) 살까요?") { if (it) buy(window["item"], window["count"]) }
    }
}

Windows.open(SHOP)
```

- `Windows.open`과 `Dialogs`는 클라이언트 스레드에서 부릅니다. 리스너도 클라이언트 스레드에서 불리므로 마인크래프트 코드를 그대로 쓸 수 있습니다.
- `Dialogs`에는 `message`, `confirm`, `input`이 있습니다. `JOptionPane`과 달리 기다리지 않고 결과를 콜백으로 줍니다.
- `window.onClosing { ... }`이 `false`를 돌려주면 플레이어가 창을 닫을 수 없습니다. 저장할지 물어볼 때 씁니다.
- `window.scale`로 창 전체를 확대하거나 축소합니다. 단위는 %입니다.
- `tabs` 안의 페이지를 `setVisible`로 숨기면 탭도 사라집니다.
- `WidgetTypes.register`로 ModernUI 뷰를 새 위젯 종류로 추가할 수 있습니다.

```kotlin
WidgetTypes.register("switch") { element ->
    val switch = Switch(element.context)
    switch.setOnCheckedChangeListener { _, isChecked -> element.changed(isChecked) }
    object : Widget(switch) {
        override val value get() = switch.isChecked
        override fun setValue(value: Any) { switch.isChecked = value as Boolean }
    }
}
```

### 실행 중에 내용 채우기

`panel` 위젯에는 실행 중에 만든 내용을 넣을 수 있습니다. 형식은 레이아웃 파일과 같고, 다시 부르면 전에 있던 위젯과 그 값, 리스너가 사라집니다.

```kotlin
val content = JsonParser.parseString("""{ "type": "button", "id": "hello", "text": "안녕" }""").asJsonObject
window.setContent("panel", content)
window.onClick("hello") { }
```

### 선택창

![아이템 선택창](docs/items.png)

```kotlin
Dialogs.createItemSelectDialog("원목 고르기", "#minecraft:logs").show { item ->
    if (item != null) println(item)
}
```

`show`는 기다리지 않고 결과를 콜백으로 줍니다. 취소하면 `null`입니다. 만든 창은 여러 번 띄울 수 있고, `initial`에 처음 선택할 값을 넣을 수 있습니다.

| 메서드 | 결과 |
|---|---|
| `createItemSelectDialog(제목, 타입)` | `Item` |
| `createBlockSelectDialog(제목, 타입)` | `Block` |
| `createEntitySelectDialog(제목, 타입)` | `EntityType` |
| `createPlayerSelectDialog(제목)` | 접속 중인 플레이어의 `GameProfile` |
| `createColorSelectDialog(제목)` | `0xRRGGBB` |
| `createFileSelectDialog(제목, 폴더, 확장자...)` | `Path` |
| `createSelectDialog(제목, 목록, 격자)` | `Choice`에 넣은 값 |

타입은 태그(`#minecraft:logs`), ID 하나(`minecraft:stone`), `null`(전부) 중 하나입니다. 태그는 월드에 들어가 있을 때만 쓸 수 있습니다.

```kotlin
val kits = listOf(
    Choice("warrior", "전사") { graphics, x, y -> graphics.renderItem(ItemStack(Items.IRON_SWORD), x, y) },
    Choice("archer", "궁수") { graphics, x, y -> graphics.renderItem(ItemStack(Items.BOW), x, y) }
)
Dialogs.createSelectDialog("직업 선택", kits).show { kit -> }
```

마우스를 올리면 포인터 옆에 이름과 ID가 뜹니다. 아이템과 블록은 인벤토리와 같은 툴팁이 나옵니다. 직접 만든 항목은 `tooltip`으로 내용을 바꿀 수 있습니다.

```kotlin
Choice("warrior", "전사").also { it.tooltip = Supplier { listOf(Component.literal("전사"), Component.literal("체력이 높음")) } }
```

모양은 `assets/universal_window/window/dialog/`의 `select.json`, `color.json`, `file.json`으로 바꿀 수 있습니다.

### 텍스처 창

GPU에서 그린 화면을 창에 띄웁니다. JSON이 필요 없습니다.

![텍스처 창](docs/texture.png)

```kotlin
// 이미 렌더링한 OpenGL 텍스처 띄우기
Windows.openTexture("카메라", 320, 180) { frame ->
    frame.copy(textureId, textureWidth, textureHeight)
}

// 아이템, 엔티티, 글자 그리기
Windows.openTexture("아이템", 240, 160) { frame ->
    frame.gui { graphics, width, height ->
        graphics.renderItem(ItemStack(Items.DIAMOND_SWORD), 4, 4)
    }
}
```

- 보이는 동안 매 프레임 렌더 스레드에서 불립니다. 최소화하거나 다른 탭에 가려지면 멈춥니다.
- `frame.target`은 이미 바인딩된 `RenderTarget`입니다. 직접 만든 셰이더나 OpenGL로 바로 그릴 수 있습니다.
- 텍스처 크기는 창 크기를 따라갑니다. 투명도는 무시하고 불투명하게 보여줍니다.
- `copy`는 마인크래프트의 OpenGL 컨텍스트나 그와 공유된 컨텍스트의 2D 텍스처만 받습니다. 업로드한 이미지처럼 첫 줄이 위쪽이면 `isTopFirst = true`를 넣습니다.
- 다른 위젯과 함께 쓰려면 JSON에 `{ "id": "view", "type": "texture", "width": 320, "height": 180 }`을 넣고 `window.setPainter("view") { frame -> ... }`를 부릅니다.

### 의존성 추가

`build.gradle.kts`

```kotlin
repositories {
	maven("https://jitpack.io")
}

dependencies {
	modImplementation("com.github.playverse-studio:universal-window:1.3.0")
}
```

`fabric.mod.json`

```json
"depends": { "universal_window": "*" }
```

## 빌드

ModernUI-MC가 옆 폴더에 있으면 그 소스를 쓰고, 없으면 Maven에서 받습니다.

```
./gradlew build
```
