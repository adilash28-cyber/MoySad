package com.adilfarm.app.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Визуально разделяет тысячи запятой прямо при вводе (например: 100000 -> 100,000).
 * Исходная строка и сохранение в базу не меняются.
 */
class ThousandsSeparatorVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val original = text.text
        if (original.isEmpty() || original.contains(' ')) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        // Разделяем целую и дробную часть:
        // - если есть точка, разделителем считается первая точка
        // - если точек нет и ровно одна запятая, оставляем как есть (возможно, пользователь ввёл дробную запятую)
        // - если запятых больше одной, тоже оставляем как есть (пользователь вставил уже отформатированное число)
        val dotIndex = original.indexOf('.')
        val commaCount = original.count { it == ',' }
        if (dotIndex == -1 && commaCount > 0) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val intPart = if (dotIndex >= 0) original.substring(0, dotIndex) else original

        // Форматируем только если целая часть состоит из 4+ цифр
        if (intPart.length < 4 || !intPart.all { it.isDigit() }) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val sb = StringBuilder()
        // origToTrans[i] = позиция в отформатированной строке для символа i исходной строки
        val origToTrans = IntArray(original.length + 1)

        val intLen = intPart.length
        for (i in 0 until intLen) {
            origToTrans[i] = sb.length
            sb.append(intPart[i])
            val remaining = intLen - 1 - i
            if (remaining > 0 && remaining % 3 == 0) {
                sb.append(',')
            }
        }

        for (i in intLen until original.length) {
            origToTrans[i] = sb.length
            sb.append(original[i])
        }
        origToTrans[original.length] = sb.length

        val formatted = sb.toString()
        val transToOrig = IntArray(formatted.length + 1)
        var origIdx = 0
        for (t in 0..formatted.length) {
            while (origIdx < original.length && origToTrans[origIdx] < t) {
                origIdx++
            }
            transToOrig[t] = origIdx.coerceIn(0, original.length)
        }

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                return origToTrans[offset.coerceIn(0, original.length)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                return transToOrig[offset.coerceIn(0, formatted.length)]
            }
        }

        return TransformedText(AnnotatedString(formatted), mapping)
    }
}
