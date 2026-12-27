package io.github.playverse.window.client

import icyllis.modernui.R
import icyllis.modernui.core.Context
import icyllis.modernui.graphics.Image
import icyllis.modernui.graphics.Rect
import icyllis.modernui.graphics.drawable.ColorDrawable
import icyllis.modernui.graphics.drawable.Drawable
import icyllis.modernui.graphics.drawable.LayerDrawable
import icyllis.modernui.graphics.drawable.ShapeDrawable
import icyllis.modernui.text.Editable
import icyllis.modernui.text.InputFilter
import icyllis.modernui.text.TextUtils
import icyllis.modernui.text.TextWatcher
import icyllis.modernui.text.method.PasswordTransformationMethod
import icyllis.modernui.view.Gravity
import icyllis.modernui.view.View
import icyllis.modernui.view.ViewGroup
import icyllis.modernui.view.ViewGroup.LayoutParams.MATCH_PARENT
import icyllis.modernui.view.ViewGroup.LayoutParams.WRAP_CONTENT
import icyllis.modernui.widget.ArrayAdapter
import icyllis.modernui.widget.Button
import icyllis.modernui.widget.CheckBox
import icyllis.modernui.widget.Checkable2
import icyllis.modernui.widget.EditText
import icyllis.modernui.widget.ImageView
import icyllis.modernui.widget.LinearLayout
import icyllis.modernui.widget.RadioButton
import icyllis.modernui.widget.ScrollView
import icyllis.modernui.widget.SeekBar
import icyllis.modernui.widget.Spinner
import icyllis.modernui.widget.Switch
import icyllis.modernui.widget.TextView
import io.github.playverse.window.api.Element
import io.github.playverse.window.api.Widget
import io.github.playverse.window.api.WidgetTypes
import net.minecraft.resources.ResourceLocation
import kotlin.math.max

internal fun registerControls() {
    WidgetTypes.register("label") { element ->
        val label = TextView(element.context)
        element.styled(label)
        label.text = element.text("text")
        if (element.has("max_lines")) {
            label.maxLines = element.int("max_lines")
            label.ellipsize = TextUtils.TruncateAt.END
        }
        if (element.has("background")) {
            val color = element.color("background", "")
            label.background = Skin { it.round(color, element.context.dp(4)) }
            label.setPadding(label.dp(12f), label.dp(5f), label.dp(12f), label.dp(5f))
        }
        Widget(label)
    }
    WidgetTypes.register("button", ::createButton)
    WidgetTypes.register("check_box") { CheckBoxWidget(it, if (it.style.isMaterial) CheckBox(it.context) else CheckBox(it.context, null, null, null)) }
    WidgetTypes.register("switch") { CheckBoxWidget(it, if (it.style.isMaterial) Switch(it.context) else CheckBox(it.context, null, null, null)) }
    WidgetTypes.register("radio_group", ::RadioWidget)
    WidgetTypes.register("text_field") { TextWidget(it, it.field()) }
    WidgetTypes.register("password_field") { TextWidget(it, it.field()) }
    WidgetTypes.register("text_area") { TextWidget(it, it.field()) }
    WidgetTypes.register("combo_box", ::ComboWidget)
    WidgetTypes.register("list", ::ListWidget)
    WidgetTypes.register("slider", ::SliderWidget)
    WidgetTypes.register("progress_bar", ::ProgressWidget)
    WidgetTypes.register("separator") { element -> Widget(Blank(element.context).also { it.background = ColorDrawable(element.color("color", "border_light")) }) }
    WidgetTypes.register("spacer") { Widget(Blank(it.context)) }
    WidgetTypes.register("image", ::createImage)
    WidgetTypes.register("texture", ::TextureWidget)
}

/** Takes no space by itself, while a plain view would take all it can get. */
private class Blank(context: Context) : View(context) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = setMeasuredDimension(resolveSize(0, widthMeasureSpec), resolveSize(0, heightMeasureSpec))
}

private val Element.style get() = (this as LayoutElement).style

private val VARIANTS = mapOf(
    "filled" to R.style.Widget_Material3_Button, "tonal" to R.style.Widget_Material3_Button_TonalButton,
    "outlined" to R.style.Widget_Material3_Button_OutlinedButton, "text" to R.style.Widget_Material3_Button_TextButton
)

private fun Element.styled(view: TextView) = style.text(view, color("color", "text"), int("size", 14))

private fun Element.field() = if (style.isMaterial) EditText(context, null, R.attr.editTextOutlinedStyle) else EditText(context)

private val Element.stroke get() = max(1, context.dp(1))

private fun Element.fieldSkin(): Skin {
    val stroke = stroke
    return Skin { brush ->
        val fill = style.color(if (isEnabled) "field" else "panel")
        val border = style.color(if (isFocused) "accent" else "border")
        if (style.isMaterial) {
            brush.round(border, context.dp(4))
            brush.round(fill, context.dp(4), stroke)
        } else {
            brush.fill(fill)
            brush.outline(border, stroke)
        }
    }
}

private fun createButton(element: Element): Widget {
    val context = element.context
    val isDefault = element.boolean("default")
    val variant = element.string("variant", if (isDefault) "filled" else "outlined")
    val material = VARIANTS[variant] ?: (element as LayoutElement).fail("variant", VARIANTS.keys.joinToString())
    val style = element.style
    val button = if (style.isMaterial) Button(context, null, null, material) else TextView(context)
    if (isDefault) (element as LayoutElement).builder.defaultButton = button
    button.text = element.text("text")
    button.setOnClickListener { element.clicked() }
    if (style.isMaterial) {
        button.typeface = Style.SANS_SERIF
        (button.background as? LayerDrawable)?.let { layers ->
            for (i in 0 until layers.numberOfLayers) (layers.getDrawable(i) as? ShapeDrawable)?.setCornerRadius(context.dp(4).toFloat())
        }
        if (element.has("color")) button.setTextColor(element.color("color", "text"))
        if (element.has("size")) button.textSize = element.int("size").toFloat()
        return Widget(button)
    }
    element.styled(button)
    button.gravity = Gravity.CENTER
    button.setPadding(context.dp(14), context.dp(5), context.dp(14), context.dp(5))
    val stroke = element.stroke
    button.background = Skin { brush ->
        raised(style, brush, stroke)
        if (isDefault && isEnabled) brush.outline(style.color("accent"), stroke * 2)
    }
    button.isFocusable = true
    return Widget(button)
}

private fun createImage(element: Element): Widget {
    val texture = ResourceLocation.tryParse(element.string("texture"))
    @Suppress("DEPRECATION")
    val image = texture?.let { Image.create(it.namespace, it.path) } ?: throw LayoutException("Texture not found: ${element.string("texture")}")
    val view = ImageView(element.context)
    view.setImage(image)
    view.adjustViewBounds = true
    if (element.has("on_click")) view.setOnClickListener { element.clicked() }
    return Widget(view)
}

private fun Element.checkSkin(isRound: Boolean): Skin {
    val size = context.dp(16)
    val stroke = stroke
    return Skin(size, size) { brush ->
        val bounds = brush.bounds
        val border = style.color(if (isEnabled && isHovered) "accent" else "border")
        val fill = style.color(if (!isEnabled) "panel" else if (isPressed) "button_pressed" else "field")
        val mark = style.color(if (isEnabled) "text" else "text_disabled")
        if (isRound) {
            val radius = bounds.width() / 2f
            brush.circle(border, radius)
            brush.circle(fill, radius - stroke)
            if (isChecked) brush.circle(mark, radius / 2)
        } else {
            brush.fill(fill)
            brush.outline(border, stroke)
            if (isChecked) {
                fun at(x: Float, y: Float) = bounds.left + bounds.width() * x to bounds.top + bounds.height() * y
                brush.line(mark, stroke * 2, at(0.24f, 0.5f), at(0.43f, 0.7f), at(0.77f, 0.28f))
            }
        }
    }
}

private class CheckBoxWidget(element: Element, private val box: Button) : Widget(box) {

    private val checkable = box as Checkable2

    override val value get() = checkable.isChecked

    init {
        element.style.text(box)
        box.text = element.text("text")
        box.gravity = Gravity.CENTER_VERTICAL
        if (box is CheckBox && !element.style.isMaterial) {
            box.buttonDrawable = element.checkSkin(false)
            box.setPadding(element.context.dp(6), 0, 0, 0)
        }
        checkable.isChecked = element.boolean("value")
        checkable.setOnCheckedChangeListener { _, isChecked -> element.changed(isChecked) }
        box.setOnClickListener { element.clicked() }
    }

    override fun setValue(value: Any) {
        checkable.isChecked = value as Boolean
    }
}

private class RadioWidget(private val element: Element) : Widget(LinearLayout(element.context)) {

    private val group = view as LinearLayout
    private val isHorizontal = element.boolean("horizontal")
    private var buttons = emptyMap<String, RadioButton>()
    private var isGroupEnabled = true

    override val value get() = buttons.entries.find { it.value.isChecked }?.key

    init {
        group.orientation = if (isHorizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        show((element as LayoutElement).options())
        if (element.has("value")) setValue(element.string("value"))
    }

    private fun show(options: List<Option>) {
        val selected = value
        group.removeAllViews()
        buttons = options.associate { it.value to create(it) }
        buttons.values.forEachIndexed { i, button ->
            val params = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
            if (i > 0) if (isHorizontal) params.marginStart = element.context.dp(12) else params.topMargin = element.context.dp(4)
            group.addView(button, params)
        }
        selected?.let(::setValue)
    }

    private fun create(option: Option): RadioButton {
        val isMaterial = element.style.isMaterial
        val button = if (isMaterial) RadioButton(element.context) else RadioButton(element.context, null, null, null)
        element.style.text(button)
        button.text = option.text
        button.gravity = Gravity.CENTER_VERTICAL
        if (!isMaterial) {
            button.buttonDrawable = element.checkSkin(true)
            button.setPadding(element.context.dp(6), 0, 0, 0)
        }
        button.isEnabled = isGroupEnabled
        button.setOnClickListener {
            setValue(option.value)
            element.changed(option.value)
        }
        return button
    }

    override fun setValue(value: Any) = buttons.forEach { (option, button) -> button.isChecked = option == value as String }

    override fun setItems(items: List<String>) = show(items.map { Option(it, it) })

    override fun setEnabled(isEnabled: Boolean) {
        isGroupEnabled = isEnabled
        buttons.values.forEach { it.isEnabled = isEnabled }
    }
}

private class TextWidget(element: Element, private val input: EditText) : Widget(input) {

    override val value get() = input.text.toString()

    init {
        val context = element.context
        val isArea = (element as LayoutElement).type == "text_area"
        val style = element.style
        style.text(input)
        input.setHintTextColor(style.color("text_disabled"))
        input.setHint(element.text("hint"))
        if (!style.isMaterial) {
            input.background = element.fieldSkin()
            input.setPadding(context.dp(6), context.dp(4), context.dp(6), context.dp(4))
        }
        input.minWidth = context.dp(140)
        if (isArea) {
            input.gravity = Gravity.TOP or Gravity.START
            input.setMinLines(element.int("rows", 4))
        } else {
            input.setSingleLine()
            input.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        }
        if (element.type == "password_field") input.setTransformationMethod(PasswordTransformationMethod.getInstance())
        if (element.has("max_length")) input.setFilters(InputFilter.LengthFilter(element.int("max_length")))
        input.setText(element.text("value"))
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable) = element.changed(s.toString())
        })
    }

    override fun setValue(value: Any) {
        if (this.value != value.toString()) input.setText(value.toString())
    }

    override fun setText(text: String) = setValue(text)
}

private class ComboWidget(private val element: Element) : Widget(if (element.style.isMaterial) Spinner(element.context) else Spinner(element.context, null, null, null)) {

    private val spinner = view as Spinner
    private val style = element.style
    private var options = emptyList<Option>()

    override val value get() = options.getOrNull(spinner.selectedItemPosition)?.value

    init {
        if (!style.isMaterial) addSkin()
        show((element as LayoutElement).options())
        if (element.has("value")) setValue(element.string("value"))
        spinner.setOnItemSelectedListener { _, _, position, _ -> options.getOrNull(position)?.let { element.changed(it.value) } }
    }

    private fun addSkin() {
        val context = element.context
        val stroke = element.stroke
        val arrow = context.dp(4)
        spinner.background = Skin(padding = Rect(context.dp(2), 0, context.dp(20), 0)) { brush ->
            raised(style, brush, stroke)
            val x = brush.bounds.right - context.dp(12)
            val y = brush.bounds.centerY() - arrow / 2
            for (i in 0..arrow) brush.fill(style.color(if (isEnabled) "text" else "text_disabled"), x - arrow + i, y + i, x + arrow - i, y + i + 1)
        }
        spinner.setPopupBackgroundDrawable(Skin(padding = Rect(stroke, stroke, stroke, stroke)) {
            it.fill(style.color("field"))
            it.outline(style.color("accent"), stroke)
        })
        spinner.dropDownVerticalOffset = 0
    }

    private fun show(options: List<Option>) {
        val selected = value
        this.options = options
        spinner.setAdapter(object : ArrayAdapter<String>(element.context, options.map { it.text }) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup) = item(options[position].text, false)
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) = item(options[position].text, true)
        })
        selected?.let(::setValue)
    }

    private fun item(text: String, isInPopup: Boolean) = TextView(element.context).also {
        style.text(it)
        it.text = text
        it.setSingleLine()
        if (style.isMaterial) it.setPadding(it.dp(12f), it.dp(8f), it.dp(12f), it.dp(8f)) else it.setPadding(it.dp(6f), it.dp(4f), it.dp(6f), it.dp(4f))
        it.layoutParams = ViewGroup.LayoutParams(if (isInPopup) MATCH_PARENT else WRAP_CONTENT, WRAP_CONTENT)
        if (isInPopup) {
            it.minWidth = spinner.width - element.stroke * 2
            it.background = Skin { brush -> if (isHovered || isPressed) brush.fill(style.color("selection")) }
        } else it.isEnabled = spinner.isEnabled
    }

    override fun setValue(value: Any) {
        val index = options.indexOfFirst { it.value == value as String }
        if (index >= 0) spinner.setSelection(index)
    }

    override fun setItems(items: List<String>) = show(items.map { Option(it, it) })
}

private class ListWidget(private val element: Element) : Widget(ScrollView(element.context)) {

    private val rows = LinearLayout(element.context)
    private var options = emptyList<Option>()
    private var selected: String? = null
    private var isGroupEnabled = true

    override val value get() = selected

    init {
        val scroll = view as ScrollView
        val stroke = element.stroke
        scroll.background = element.fieldSkin()
        val padding = if (element.style.isMaterial) element.context.dp(4) else stroke
        scroll.setPadding(padding, padding, padding, padding)
        scroll.minimumHeight = element.context.dp(48)
        scroll.minimumWidth = element.context.dp(100)
        rows.orientation = LinearLayout.VERTICAL
        scroll.addView(rows, MATCH_PARENT, WRAP_CONTENT)
        if (element.has("value")) selected = element.string("value")
        show((element as LayoutElement).options())
    }

    private fun show(options: List<Option>) {
        this.options = options
        if (options.none { it.value == selected }) selected = null
        rows.removeAllViews()
        for (option in options) {
            val row = TextView(element.context)
            val style = element.style
            style.text(row)
            row.text = option.text
            row.isEnabled = isGroupEnabled
            row.setPadding(row.dp(6f), row.dp(3f), row.dp(6f), row.dp(3f))
            if (style.isMaterial) row.setPadding(row.dp(10f), row.dp(7f), row.dp(10f), row.dp(7f))
            row.background = Skin { brush ->
                val isSelected = option.value == selected
                if (style.isMaterial) {
                    if (isSelected || isHovered) brush.round(if (isSelected) style.color("selection") else style.hover(), element.context.dp(4))
                } else if (isSelected) brush.fill(style.color("selection"))
            }
            row.setOnClickListener {
                setValue(option.value)
                element.changed(option.value)
                element.clicked()
            }
            rows.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    override fun setValue(value: Any) {
        selected = value as String
        for (i in 0 until rows.childCount) rows.getChildAt(i).invalidate()
    }

    override fun setItems(items: List<String>) = show(items.map { Option(it, it) })

    override fun setEnabled(isEnabled: Boolean) {
        isGroupEnabled = isEnabled
        view.isEnabled = isEnabled
        for (i in 0 until rows.childCount) rows.getChildAt(i).isEnabled = isEnabled
    }
}

private class SliderWidget(element: Element) : Widget(if (element.style.isMaterial) SeekBar(element.context) else SeekBar(element.context, null, null, null)) {

    private val bar = view as SeekBar

    override val value get() = bar.progress

    init {
        bar.max = element.int("max", 100)
        bar.min = element.int("min")
        bar.progress = element.int("value", bar.min)
        bar.minimumWidth = element.context.dp(140)
        if (!element.style.isMaterial) addSkin(element)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) = element.changed(progress)
        })
    }

    private fun addSkin(element: Element) {
        val context = element.context
        val style = element.style
        val stroke = element.stroke
        val thumbWidth = context.dp(10)
        val thumbHeight = context.dp(18)
        bar.progressDrawable = Skin(context.dp(140), thumbHeight) { brush ->
            val bounds = brush.bounds
            val top = bounds.centerY() - context.dp(2)
            val bottom = bounds.centerY() + context.dp(2)
            brush.fill(style.color("field"), top = top, bottom = bottom)
            brush.fill(style.color("selection"), top = top, right = bounds.left + bounds.width() * level / Drawable.MAX_LEVEL, bottom = bottom)
            brush.outline(style.color("border"), stroke, top = top, bottom = bottom)
        }
        bar.thumb = Skin(thumbWidth, thumbHeight) { raised(style, it, stroke) }
        bar.thumbOffset = thumbWidth / 2
        bar.setPadding(thumbWidth / 2, 0, thumbWidth / 2, 0)
    }

    override fun setValue(value: Any) {
        bar.progress = (value as Number).toInt()
    }
}

private class ProgressWidget(element: Element) : Widget(TextView(element.context)) {

    private val min = element.int("min")
    private val max = element.int("max", 100)
    private val showsText = element.boolean("show_text")
    private val label = view as TextView

    override var value = element.int("value", min)
        private set

    init {
        val stroke = element.stroke
        val style = element.style
        style.text(label, size = 12)
        label.gravity = Gravity.CENTER
        label.minWidth = element.context.dp(140)
        if (style.isMaterial && !showsText) label.height = element.context.dp(4)
        label.background = Skin { brush ->
            val ratio = ((value - min).toFloat() / max(1, max - min)).coerceIn(0f, 1f)
            val right = brush.bounds.left + (brush.bounds.width() * ratio).toInt()
            if (style.isMaterial) {
                val radius = brush.bounds.height() / 2
                brush.round(style.color("surface_container_highest"), radius)
                if (ratio > 0) brush.round(style.color(if (showsText) "primary_container" else "accent"), radius, right = max(right, brush.bounds.left + radius * 2))
            } else {
                brush.fill(style.color("field"))
                brush.fill(style.color("selection"), right = right)
                brush.outline(style.color("border"), stroke)
            }
        }
        update()
    }

    private fun update() {
        if (showsText) label.text = "${(value - min) * 100L / max(1, max - min)}%"
        label.invalidate()
    }

    override fun setValue(value: Any) {
        this.value = (value as Number).toInt()
        update()
    }
}
