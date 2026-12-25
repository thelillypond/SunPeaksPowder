package com.thelillypond.sunpeakspowder.log

import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Offset
import com.thelillypond.sunpeakspowder.R

/** A themed collection of stickers shown as one tab in the picker. */
data class StickerCategory(val title: String, val stickers: List<Int>)

/** Registry of all bundled photo stickers (20 per category). */
object StickerPack {
    private val yeti = listOf(
    R.drawable.sticker_yeti_01,
    R.drawable.sticker_yeti_02,
    R.drawable.sticker_yeti_03,
    R.drawable.sticker_yeti_04,
    R.drawable.sticker_yeti_05,
    R.drawable.sticker_yeti_06,
    R.drawable.sticker_yeti_07,
    R.drawable.sticker_yeti_08,
    R.drawable.sticker_yeti_09,
    R.drawable.sticker_yeti_10,
    R.drawable.sticker_yeti_11,
    R.drawable.sticker_yeti_12,
    R.drawable.sticker_yeti_13,
    R.drawable.sticker_yeti_14,
    R.drawable.sticker_yeti_15,
    R.drawable.sticker_yeti_16,
    R.drawable.sticker_yeti_17,
    R.drawable.sticker_yeti_18,
    R.drawable.sticker_yeti_19,
    R.drawable.sticker_yeti_20,
    )
    private val wildlife = listOf(
    R.drawable.sticker_animal_01,
    R.drawable.sticker_animal_02,
    R.drawable.sticker_animal_03,
    R.drawable.sticker_animal_04,
    R.drawable.sticker_animal_05,
    R.drawable.sticker_animal_06,
    R.drawable.sticker_animal_07,
    R.drawable.sticker_animal_08,
    R.drawable.sticker_animal_09,
    R.drawable.sticker_animal_10,
    R.drawable.sticker_animal_11,
    R.drawable.sticker_animal_12,
    R.drawable.sticker_animal_13,
    R.drawable.sticker_animal_14,
    R.drawable.sticker_animal_15,
    R.drawable.sticker_animal_16,
    R.drawable.sticker_animal_17,
    R.drawable.sticker_animal_18,
    R.drawable.sticker_animal_19,
    R.drawable.sticker_animal_20,
    )
    private val promo = listOf(
        R.drawable.sticker_promo_01,
        R.drawable.sticker_promo_02,
        R.drawable.sticker_promo_03,
        R.drawable.sticker_promo_04,
        R.drawable.sticker_promo_05,
        R.drawable.sticker_promo_06,
        R.drawable.sticker_promo_07,
        R.drawable.sticker_promo_08,
        R.drawable.sticker_promo_09,
    )
    val categories = listOf(
        StickerCategory("Shred & Yeti", yeti),
        StickerCategory("Canadian Wildlife", wildlife),
        StickerCategory("Promo & QR", promo),
    )
}

/**
 * A sticker dropped on the photo. [offset] is the sticker's CENTER in preview-view pixels;
 * [scale] and [rotation] (degrees) apply around that center.
 */
data class PlacedSticker(
    val id: Long,
    @DrawableRes val resId: Int,
    val offset: Offset,
    val scale: Float = 1f,
    val rotation: Float = 0f,
)
