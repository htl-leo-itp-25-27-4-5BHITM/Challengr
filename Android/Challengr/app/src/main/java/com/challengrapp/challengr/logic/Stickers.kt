package com.challengrapp.challengr.logic

import androidx.annotation.DrawableRes
import com.challengrapp.challengr.R

/** Sammel-Sticker, gleiche IDs wie `StickerCatalog` am Server und iOS `Stickers.all`. Die Namen stehen so auf den Bildern. */
enum class Sticker(val id: String, val label: String, @param:DrawableRes val image: Int) {
    AURA("aura", "+1000 Aura", R.drawable.sticker_aura),
    GOGOGO("gogogo", "Gogogo", R.drawable.sticker_gogogo),
    ONE_HIT("1hit", "1 Hit", R.drawable.sticker_1hit),
    LOCKED("locked", "Locked in", R.drawable.sticker_locked),
    MVP("mvp", "MVP", R.drawable.sticker_mvp),
    SCHULARBEIT("schularbeit", "Nach der Schularbeit", R.drawable.sticker_schularbeit),
    VORBEI("vorbei", "Noch nicht vorbei", R.drawable.sticker_vorbei),
    FARMING("farming", "Aura Farming", R.drawable.sticker_farming),
    SKILL_ISSUE("skillissue", "Skill Issue", R.drawable.sticker_skillissue),
    OIDA("oida", "Oida", R.drawable.sticker_oida),
    MINUS_AURA("minusaura", "-1000 Aura", R.drawable.sticker_minusaura),
    BRO_DACHTE("brodachte", "Bro dachte", R.drawable.sticker_brodachte),
    DISKUSSION("diskussion", "Diskussion beendet", R.drawable.sticker_diskussion),
    BABA("baba", "Baba", R.drawable.sticker_baba),
    HUE("hue", "Hü? Nie gsehn", R.drawable.sticker_hue),
    CRAZY("crazy", "Das crazy", R.drawable.sticker_crazy),
    ONE_V_ONE("1v1", "1v1 mich", R.drawable.sticker_1v1),
    BIG_BRAIN("bigbrain", "Big Brain", R.drawable.sticker_bigbrain),
    ZAUBER("zauber", "Lernen? Ich zauber", R.drawable.sticker_zauber),
    NAECHSTE("naechste", "Wer ist der Nächste?", R.drawable.sticker_naechste);

    companion object {
        /** `null` bei Stickern, die diese App noch nicht kennt */
        fun from(id: String?) = entries.firstOrNull { it.id == id }
    }
}
