package com.example.data.adapters

data class TelecomBundleOption(
    val id: String,
    val providerCode: String,
    val nameAr: String,
    val nameEn: String,
    val serviceType: String,
    val amountCents: Long
)

data class ProviderAdapterDescriptor(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val type: String,
    val feeBps: Long,
    val minFeeCents: Long,
    val integrationStatusAr: String,
    val integrationStatusEn: String
)

data class AdapterExecutionResult(
    val accepted: Boolean,
    val providerRef: String,
    val adapterMode: String,
    val messageAr: String,
    val messageEn: String
)

interface TelecomProviderAdapter {
    val providerCode: String
    suspend fun executeTopUp(
        phoneNumber: String,
        bundle: TelecomBundleOption,
        referenceNumber: String
    ): AdapterExecutionResult
}

interface PaymentProviderAdapter {
    val providerCode: String
    suspend fun executeRailOperation(
        accountOrReference: String,
        amountCents: Long,
        direction: String,
        referenceNumber: String
    ): AdapterExecutionResult
}

class SudanSandboxTelecomAdapter(
    override val providerCode: String
) : TelecomProviderAdapter {
    override suspend fun executeTopUp(
        phoneNumber: String,
        bundle: TelecomBundleOption,
        referenceNumber: String
    ): AdapterExecutionResult {
        return AdapterExecutionResult(
            accepted = true,
            providerRef = "SBX-$providerCode-$referenceNumber",
            adapterMode = "SANDBOX",
            messageAr = "تم تنفيذ العملية في وضع المحاكاة التجريبية (يتطلب ربط API شركة الاتصالات للعمليات الحقيقية)",
            messageEn = "Executed in Sandbox Adapter mode (live telecom API credentials required for real settlement)"
        )
    }
}

class SudanSandboxBankAdapter(
    override val providerCode: String
) : PaymentProviderAdapter {
    override suspend fun executeRailOperation(
        accountOrReference: String,
        amountCents: Long,
        direction: String,
        referenceNumber: String
    ): AdapterExecutionResult {
        return AdapterExecutionResult(
            accepted = true,
            providerRef = "SBX-BANK-$providerCode-$referenceNumber",
            adapterMode = "SANDBOX",
            messageAr = "تم تسجيل العملية عبر محول الربط التجريبي (بانتظار اعتماد البنك ومفاتيح الربط الرسمية)",
            messageEn = "Recorded via Sandbox Bank Adapter (pending official bank API keys & CBoS licensing)"
        )
    }
}

object SudanPartnerCatalog {
    val telecomProviders = listOf(
        ProviderAdapterDescriptor(
            code = "ZAIN",
            nameAr = "زين السودان",
            nameEn = "Zain Sudan",
            type = "TELECOM",
            feeBps = 0L,
            minFeeCents = 0L,
            integrationStatusAr = "محول تجريبي (Sandbox)",
            integrationStatusEn = "Sandbox Adapter"
        ),
        ProviderAdapterDescriptor(
            code = "SUDANI",
            nameAr = "سوداني",
            nameEn = "Sudani",
            type = "TELECOM",
            feeBps = 0L,
            minFeeCents = 0L,
            integrationStatusAr = "محول تجريبي (Sandbox)",
            integrationStatusEn = "Sandbox Adapter"
        ),
        ProviderAdapterDescriptor(
            code = "MTN",
            nameAr = "إم تي إن السودان",
            nameEn = "MTN Sudan",
            type = "TELECOM",
            feeBps = 0L,
            minFeeCents = 0L,
            integrationStatusAr = "محول تجريبي (Sandbox)",
            integrationStatusEn = "Sandbox Adapter"
        )
    )

    val bankAndBillerProviders = listOf(
        ProviderAdapterDescriptor(
            code = "BOK_BANKAK",
            nameAr = "بنك الخرطوم (بنكك)",
            nameEn = "Bank of Khartoum (Bankak)",
            type = "BANK",
            feeBps = 75L,
            minFeeCents = 500L,
            integrationStatusAr = "واجهة ربط جاهزة - بانتظار مفاتيح البنك",
            integrationStatusEn = "Adapter Ready – Pending Partner API Key"
        ),
        ProviderAdapterDescriptor(
            code = "FAISAL_ISLAMIC",
            nameAr = "بنك فيصل الإسلامي (فوري)",
            nameEn = "Faisal Islamic Bank (Fawry)",
            type = "BANK",
            feeBps = 75L,
            minFeeCents = 500L,
            integrationStatusAr = "واجهة ربط جاهزة - بانتظار مفاتيح البنك",
            integrationStatusEn = "Adapter Ready – Pending Partner API Key"
        ),
        ProviderAdapterDescriptor(
            code = "OMDURMAN_OCASH",
            nameAr = "بنك أم درمان الوطني (أوكاش)",
            nameEn = "Omdurman National Bank (Ocash)",
            type = "BANK",
            feeBps = 75L,
            minFeeCents = 500L,
            integrationStatusAr = "واجهة ربط جاهزة - بانتظار مفاتيح البنك",
            integrationStatusEn = "Adapter Ready – Pending Partner API Key"
        ),
        ProviderAdapterDescriptor(
            code = "SIB_BANK",
            nameAr = "البنك الإسلامي السوداني (SIB)",
            nameEn = "Sudanese Islamic Bank (SIB)",
            type = "BANK",
            feeBps = 75L,
            minFeeCents = 500L,
            integrationStatusAr = "واجهة ربط جاهزة - بانتظار مفاتيح البنك",
            integrationStatusEn = "Adapter Ready – Pending Partner API Key"
        ),
        ProviderAdapterDescriptor(
            code = "EBS_SUDAN",
            nameAr = "شركة الخدمات المصرفية الإلكترونية (EBS)",
            nameEn = "Electronic Banking Services (EBS)",
            type = "PAYMENT_GATEWAY",
            feeBps = 100L,
            minFeeCents = 500L,
            integrationStatusAr = "واجهة ربط جاهزة - بانتظار ترخيص EBS",
            integrationStatusEn = "Adapter Ready – Pending EBS Licensing"
        ),
        ProviderAdapterDescriptor(
            code = "NEC_ELECTRICITY",
            nameAr = "كهرباء السودان (الدفع المسبق)",
            nameEn = "Sudan Electricity (Prepaid)",
            type = "BILLER",
            feeBps = 50L,
            minFeeCents = 300L,
            integrationStatusAr = "محول تجريبي للفواتير",
            integrationStatusEn = "Sandbox Biller Adapter"
        )
    )

    val telecomBundles = listOf(
        TelecomBundleOption("zain_air_500", "ZAIN", "رصيد زين 500 ج.س", "Zain 500 SDG Airtime", "AIRTIME", 50_000L),
        TelecomBundleOption("zain_air_2000", "ZAIN", "رصيد زين 2,000 ج.س", "Zain 2,000 SDG Airtime", "AIRTIME", 200_000L),
        TelecomBundleOption("zain_data_5gb", "ZAIN", "باقة زين 5GB الشهرية", "Zain 5GB Monthly Data", "DATA_BUNDLE", 350_000L),
        TelecomBundleOption("sudani_air_500", "SUDANI", "رصيد سوداني 500 ج.س", "Sudani 500 SDG Airtime", "AIRTIME", 50_000L),
        TelecomBundleOption("sudani_air_1500", "SUDANI", "رصيد سوداني 1,500 ج.س", "Sudani 1,500 SDG Airtime", "AIRTIME", 150_000L),
        TelecomBundleOption("sudani_data_10gb", "SUDANI", "سوداني نت 10GB", "Sudani Net 10GB", "DATA_BUNDLE", 450_000L),
        TelecomBundleOption("mtn_air_500", "MTN", "رصيد MTN 500 ج.س", "MTN 500 SDG Airtime", "AIRTIME", 50_000L),
        TelecomBundleOption("mtn_air_2500", "MTN", "رصيد MTN 2,500 ج.س", "MTN 2,500 SDG Airtime", "AIRTIME", 250_000L),
        TelecomBundleOption("mtn_data_4gb", "MTN", "باقة MTN 4GB الذكية", "MTN 4GB Smart Data", "DATA_BUNDLE", 320_000L)
    )

    val defaultServiceConfigs = listOf(
        com.example.data.model.ServiceConfig("APP_GLOBAL", "APP_GLOBAL", "J-CASH Android App", "SYSTEM", true, 0.0, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("BOK_BANKAK", "BOK_BANKAK", "بنك الخرطوم (بنكك)", "BANK", true, 0.75, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("FAISAL_ISLAMIC", "FAISAL_ISLAMIC", "بنك فيصل (فوري)", "BANK", true, 0.75, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("OMDURMAN_OCASH", "OMDURMAN_OCASH", "أم درمان الوطني (أوكاش)", "BANK", true, 0.75, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("SIB_BANK", "SIB_BANK", "البنك الإسلامي السوداني", "BANK", true, 0.75, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("ZAIN", "ZAIN", "زين السودان", "TELECOM", true, 0.0, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("SUDANI", "SUDANI", "سوداني", "TELECOM", true, 0.0, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("MTN", "MTN", "MTN السودان", "TELECOM", true, 0.0, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("PUBG_MOBILE", "PUBG_MOBILE", "PUBG Mobile UC", "GAMES", true, 0.0, 2.0, "1.0.0"),
        com.example.data.model.ServiceConfig("FREE_FIRE", "FREE_FIRE", "Free Fire Diamonds", "GAMES", true, 0.0, 3.0, "1.0.0"),
        com.example.data.model.ServiceConfig("GOOGLE_PLAY", "GOOGLE_PLAY", "Google Play Cards", "APPS", true, 1.5, 0.0, "1.0.0"),
        com.example.data.model.ServiceConfig("STREAMING_APPS", "STREAMING_APPS", "Streaming & Stores", "APPS", true, 1.0, 0.0, "1.0.0")
    )

    val defaultDigitalProducts = listOf(
        com.example.data.model.DigitalProduct("pubg_60_uc", "pubg_60_uc", "PUBG_UC_60", "PUBG_MOBILE", "PUBG Mobile 60 UC", "PUBG", 190_000L, true),
        com.example.data.model.DigitalProduct("pubg_325_uc", "pubg_325_uc", "PUBG_UC_325", "PUBG_MOBILE", "PUBG Mobile 325 UC", "PUBG", 920_000L, true),
        com.example.data.model.DigitalProduct("pubg_660_uc", "pubg_660_uc", "PUBG_UC_660", "PUBG_MOBILE", "PUBG Mobile 660 UC", "PUBG", 1_800_000L, true),
        com.example.data.model.DigitalProduct("ff_100_dia", "ff_100_dia", "FF_DIA_100", "FREE_FIRE", "Free Fire 100 + 10 Diamonds", "FREE_FIRE", 210_000L, true),
        com.example.data.model.DigitalProduct("ff_530_dia", "ff_530_dia", "FF_DIA_530", "FREE_FIRE", "Free Fire 530 Diamonds", "FREE_FIRE", 980_000L, true),
        com.example.data.model.DigitalProduct("gp_10_usd", "gp_10_usd", "GP_CARD_10", "GOOGLE_PLAY", "Google Play Card \$10 (US)", "GOOGLE_PLAY", 2_450_000L, true),
        com.example.data.model.DigitalProduct("gp_25_usd", "gp_25_usd", "GP_CARD_25", "GOOGLE_PLAY", "Google Play Card \$25 (US)", "GOOGLE_PLAY", 6_050_000L, true),
        com.example.data.model.DigitalProduct("stream_shahid_1m", "stream_shahid_1m", "SHAHID_VIP_1M", "STREAMING_APPS", "Shahid VIP 1 Month", "STREAMING", 1_400_000L, true),
        com.example.data.model.DigitalProduct("stream_spotify_1m", "stream_spotify_1m", "SPOTIFY_1M", "STREAMING_APPS", "Spotify Premium 1 Month", "STREAMING", 1_650_000L, true)
    )

    fun telecomAdapter(code: String): TelecomProviderAdapter = SudanSandboxTelecomAdapter(code)
    fun bankAdapter(code: String): PaymentProviderAdapter = SudanSandboxBankAdapter(code)
}
