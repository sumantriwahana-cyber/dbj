package com.example.data.local

import androidx.annotation.DrawableRes
import com.example.R

data class MenuPhotoPreset(
    val key: String,
    val label: String
)

object MenuPhotoCatalog {
    val presets: List<MenuPhotoPreset> = listOf(
        MenuPhotoPreset("img_ayam_bakar", "Ayam Bakar Utuh"),
        MenuPhotoPreset("img_ayam_bakar_potongan", "Ayam Bakar Potongan"),
        MenuPhotoPreset("img_ayam_bakar_kampung", "Ayam Bakar Kampung"),
        MenuPhotoPreset("img_ayam_goreng_lunak", "Ayam Goreng Lunak"),
        MenuPhotoPreset("img_paket_nasi_ayam_bakar", "Paket Nasi Ayam Bakar"),
        MenuPhotoPreset("img_paket_nasi_ayam_terasi", "Paket Nasi Ayam Terasi"),
        MenuPhotoPreset("img_tumpeng_nasi_kuning", "Tumpeng Nasi Kuning"),
        MenuPhotoPreset("img_tumpeng_nasi_putih", "Tumpeng Nasi Putih"),
        MenuPhotoPreset("img_hampers", "Hampers"),
        MenuPhotoPreset("img_hantaran", "Hantaran"),
        MenuPhotoPreset("img_sari_kedelai", "Minuman / Sari Kedelai")
    )

    fun inferPhotoKey(menuName: String, categoryName: String = "Makanan"): String {
        val n = menuName.lowercase()
        return when {
            "tumpeng" in n && "kuning" in n -> "img_tumpeng_nasi_kuning"
            "tumpeng" in n && "putih" in n -> "img_tumpeng_nasi_putih"
            "tumpeng" in n -> "img_tumpeng_nasi_kuning"
            "hamper" in n || "besek" in n -> "img_hampers"
            "hantaran" in n || "ingkung" in n || "kenduri" in n -> "img_hantaran"
            "terasi" in n -> "img_paket_nasi_ayam_terasi"
            ("paket" in n || "nasi" in n) && "bakar" in n -> "img_paket_nasi_ayam_bakar"
            "kampung" in n -> "img_ayam_bakar_kampung"
            "lunak" in n || "goreng" in n || "kremes" in n -> "img_ayam_goreng_lunak"
            "potong" in n || "paha" in n || "dada" in n -> "img_ayam_bakar_potongan"
            "kedelai" in n || categoryName.equals("Minuman", ignoreCase = true) ||
                "es " in n || "teh" in n || "jus" in n || "minum" in n -> "img_sari_kedelai"
            else -> "img_ayam_bakar"
        }
    }

    fun resolveEffectiveKey(
        photoKey: String,
        menuName: String,
        categoryName: String = "Makanan"
    ): String {
        if (MenuGalleryStorage.isGalleryKey(photoKey)) return photoKey
        val inferred = inferPhotoKey(menuName, categoryName)
        return when {
            photoKey.isBlank() -> inferred
            photoKey == "img_ayam_bakar" && inferred != "img_ayam_bakar" -> inferred
            presets.any { it.key == photoKey } -> photoKey
            else -> inferred
        }
    }

    @DrawableRes
    fun drawableFor(
        photoKey: String,
        menuName: String,
        categoryName: String = "Makanan"
    ): Int {
        return when (resolveEffectiveKey(photoKey, menuName, categoryName)) {
            "img_ayam_bakar_potongan" -> R.drawable.img_ayam_bakar_potongan
            "img_paket_nasi_ayam_bakar" -> R.drawable.img_paket_nasi_ayam_bakar
            "img_paket_nasi_ayam_terasi" -> R.drawable.img_paket_nasi_ayam_terasi
            "img_tumpeng_nasi_kuning" -> R.drawable.img_tumpeng_nasi_kuning
            "img_tumpeng_nasi_putih" -> R.drawable.img_tumpeng_nasi_putih
            "img_hampers" -> R.drawable.img_hampers
            "img_hantaran" -> R.drawable.img_hantaran
            "img_ayam_bakar_kampung" -> R.drawable.img_ayam_bakar_kampung
            "img_ayam_goreng_lunak" -> R.drawable.img_ayam_goreng_lunak
            "img_sari_kedelai" -> R.drawable.img_sari_kedelai
            else -> R.drawable.img_ayam_bakar
        }
    }
}
