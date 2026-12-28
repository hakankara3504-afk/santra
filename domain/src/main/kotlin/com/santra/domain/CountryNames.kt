package com.santra.domain

/** Sağlayıcının İngilizce ülke adlarının Türkçe karşılıkları; listede olmayan ad olduğu gibi kalır. */
object CountryNames {
    fun turkish(raw: String): String = NAMES[raw.trim().replace(' ', '-')] ?: TENNIS[raw] ?: raw

    private val TENNIS = mapOf(
        "Atp Singles" to "ATP Tek erkekler", "Atp Doubles" to "ATP Çift erkekler",
        "Wta Singles" to "WTA Tek kadınlar", "Wta Doubles" to "WTA Çift kadınlar",
        "Challenger Men Singles" to "Challenger Tek erkekler", "Challenger Men Doubles" to "Challenger Çift erkekler",
        "Challenger Women Singles" to "Challenger Tek kadınlar", "Challenger Women Doubles" to "Challenger Çift kadınlar",
        "Itf Men Singles" to "ITF Tek erkekler", "Itf Men Doubles" to "ITF Çift erkekler",
        "Itf Women Singles" to "ITF Tek kadınlar", "Itf Women Doubles" to "ITF Çift kadınlar",
    )

    private val NAMES = mapOf(
        "Turkey" to "Türkiye", "England" to "İngiltere", "Spain" to "İspanya", "Germany" to "Almanya",
        "Italy" to "İtalya", "France" to "Fransa", "World" to "Dünya", "Europe" to "Avrupa",
        "Netherlands" to "Hollanda", "Portugal" to "Portekiz", "Belgium" to "Belçika", "Scotland" to "İskoçya",
        "Wales" to "Galler", "Ireland" to "İrlanda", "Northern-Ireland" to "Kuzey İrlanda", "Greece" to "Yunanistan",
        "Austria" to "Avusturya", "Switzerland" to "İsviçre", "Denmark" to "Danimarka", "Sweden" to "İsveç",
        "Norway" to "Norveç", "Finland" to "Finlandiya", "Iceland" to "İzlanda", "Poland" to "Polonya",
        "Czech-Republic" to "Çekya", "Slovakia" to "Slovakya", "Slovenia" to "Slovenya", "Croatia" to "Hırvatistan",
        "Serbia" to "Sırbistan", "Bosnia" to "Bosna-Hersek", "Montenegro" to "Karadağ", "Macedonia" to "Kuzey Makedonya",
        "Albania" to "Arnavutluk", "Kosovo" to "Kosova", "Bulgaria" to "Bulgaristan", "Romania" to "Romanya",
        "Hungary" to "Macaristan", "Ukraine" to "Ukrayna", "Russia" to "Rusya", "Belarus" to "Belarus",
        "Moldova" to "Moldova", "Georgia" to "Gürcistan", "Armenia" to "Ermenistan", "Azerbaidjan" to "Azerbaycan",
        "Azerbaijan" to "Azerbaycan", "Kazakhstan" to "Kazakistan", "Uzbekistan" to "Özbekistan", "Kyrgyzstan" to "Kırgızistan",
        "Turkmenistan" to "Türkmenistan", "Tajikistan" to "Tacikistan", "Estonia" to "Estonya", "Latvia" to "Letonya",
        "Lithuania" to "Litvanya", "Luxembourg" to "Lüksemburg", "Malta" to "Malta", "Cyprus" to "Kıbrıs",
        "Israel" to "İsrail", "Andorra" to "Andorra", "San-Marino" to "San Marino", "Gibraltar" to "Cebelitarık",
        "Faroe-Islands" to "Faroe Adaları", "USA" to "ABD", "Canada" to "Kanada", "Mexico" to "Meksika",
        "Brazil" to "Brezilya", "Argentina" to "Arjantin", "Uruguay" to "Uruguay", "Paraguay" to "Paraguay",
        "Chile" to "Şili", "Peru" to "Peru", "Colombia" to "Kolombiya", "Ecuador" to "Ekvador",
        "Venezuela" to "Venezuela", "Bolivia" to "Bolivya", "Costa-Rica" to "Kosta Rika", "Panama" to "Panama",
        "Honduras" to "Honduras", "Guatemala" to "Guatemala", "El-Salvador" to "El Salvador", "Nicaragua" to "Nikaragua",
        "Jamaica" to "Jamaika", "Haiti" to "Haiti", "Cuba" to "Küba", "Japan" to "Japonya",
        "South-Korea" to "Güney Kore", "China" to "Çin", "India" to "Hindistan", "Indonesia" to "Endonezya",
        "Malaysia" to "Malezya", "Thailand" to "Tayland", "Vietnam" to "Vietnam", "Singapore" to "Singapur",
        "Philippines" to "Filipinler", "Australia" to "Avustralya", "New-Zealand" to "Yeni Zelanda", "Iran" to "İran",
        "Iraq" to "Irak", "Saudi-Arabia" to "Suudi Arabistan", "United-Arab-Emirates" to "BAE", "Qatar" to "Katar",
        "Kuwait" to "Kuveyt", "Bahrain" to "Bahreyn", "Oman" to "Umman", "Jordan" to "Ürdün",
        "Lebanon" to "Lübnan", "Syria" to "Suriye", "Palestine" to "Filistin", "Yemen" to "Yemen",
        "Egypt" to "Mısır", "Morocco" to "Fas", "Algeria" to "Cezayir", "Tunisia" to "Tunus",
        "Libya" to "Libya", "Sudan" to "Sudan", "South-Africa" to "Güney Afrika", "Nigeria" to "Nijerya",
        "Ghana" to "Gana", "Senegal" to "Senegal", "Cameroon" to "Kamerun", "Ivory-Coast" to "Fildişi Sahili",
        "Kenya" to "Kenya", "Ethiopia" to "Etiyopya", "Tanzania" to "Tanzanya", "Uganda" to "Uganda",
        "Zambia" to "Zambiya", "Zimbabwe" to "Zimbabve", "Angola" to "Angola", "Mali" to "Mali",
        "Asia" to "Asya", "Africa" to "Afrika", "Bangladesh" to "Bangladeş", "Pakistan" to "Pakistan",
        "Taiwan" to "Tayvan", "Hong-Kong" to "Hong Kong",
    )
}
