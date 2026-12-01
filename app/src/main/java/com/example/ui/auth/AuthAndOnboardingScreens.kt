package com.example.ui.auth

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.i18n.LocalAppStrings
import com.example.core.security.SecurityUtils
import com.example.core.security.findFragmentActivity
import com.example.ui.components.JCASHBrandLogo
import com.example.ui.components.SandboxModeBanner
import com.example.ui.theme.BrandRoyalBlue
import com.example.ui.theme.EmeraldPrimary
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class PendingPhoneRegistration(
    val fullName: String,
    val phone: String,
    val pin: String
)

fun signOutUser(
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                Firebase.auth.signOut()
            } finally {
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    isArabic: Boolean,
    onToggleLanguage: () -> Unit,
    onPrepareRegistration: (PendingPhoneRegistration?) -> Unit = {},
    onAuthSuccess: (PendingPhoneRegistration?) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var authTab by remember { mutableIntStateOf(0) } // 0 = Sign In, 1 = Create Account
    var fullName by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("+249") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var acceptedTerms by remember { mutableStateOf(false) }

    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var otpInput by remember { mutableStateOf("") }
    var resendSeconds by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) {
            delay(1000)
            resendSeconds -= 1
        }
    }

    fun pendingRegistrationOrNull(): PendingPhoneRegistration? {
        return if (authTab == 1) {
            PendingPhoneRegistration(
                fullName = fullName.trim(),
                phone = SecurityUtils.normalizeSudanesePhone(phoneInput),
                pin = pin
            )
        } else null
    }

    fun signInWithPhoneCredential(credential: PhoneAuthCredential) {
        scope.launch {
            isLoading = true
            errorMessage = null
            val pending = pendingRegistrationOrNull()
            onPrepareRegistration(pending)
            try {
                Firebase.auth.signInWithCredential(credential).await()
                isLoading = false
                onAuthSuccess(pending)
            } catch (e: Exception) {
                onPrepareRegistration(null)
                isLoading = false
                errorMessage = e.localizedMessage ?: if (isArabic) "فشل التحقق من رمز OTP" else "OTP verification failed"
            }
        }
    }

    fun startPhoneVerification(forceResend: Boolean = false) {
        val normalizedPhone = SecurityUtils.normalizeSudanesePhone(phoneInput)
        if (authTab == 1) {
            when {
                fullName.trim().length < 2 -> {
                    errorMessage = if (isArabic) "يرجى إدخال الاسم الكامل" else "Enter your full name"
                    return
                }
                !SecurityUtils.isValidSudanesePhone(normalizedPhone) -> {
                    errorMessage = if (isArabic) "أدخل رقم هاتف سوداني صحيح (+249...)" else "Enter a valid Sudanese phone (+249...)"
                    return
                }
                pin.length != 4 -> {
                    errorMessage = if (isArabic) "الرقم السري يجب أن يكون 4 أرقام" else "Wallet PIN must be 4 digits"
                    return
                }
                pin != confirmPin -> {
                    errorMessage = if (isArabic) "الرقم السري غير متطابق" else "PINs do not match"
                    return
                }
                !acceptedTerms -> {
                    errorMessage = if (isArabic) "يجب الموافقة على الشروط والأحكام" else "Accept Terms & Conditions first"
                    return
                }
            }
        } else if (!SecurityUtils.isValidSudanesePhone(normalizedPhone)) {
            errorMessage = if (isArabic) "أدخل رقم هاتف سوداني صحيح (+249...)" else "Enter a valid Sudanese phone (+249...)"
            return
        }

        val activity: Activity? = context.findFragmentActivity()
        if (activity == null) {
            errorMessage = if (isArabic) "تعذر الوصول إلى نافذة التحقق" else "Activity context unavailable"
            return
        }

        errorMessage = null
        infoMessage = null
        isLoading = true
        Firebase.auth.setLanguageCode(if (isArabic) "ar" else "en")

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                signInWithPhoneCredential(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                isLoading = false
                errorMessage = e.localizedMessage ?: if (isArabic) "تعذر إرسال رمز التحقق SMS" else "Failed to send SMS code"
            }

            override fun onCodeSent(
                verId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                isLoading = false
                verificationId = verId
                resendToken = token
                resendSeconds = 60
                infoMessage = if (isArabic) {
                    "تم إرسال رمز التحقق عبر SMS إلى $normalizedPhone"
                } else {
                    "SMS verification code sent to $normalizedPhone"
                }
            }
        }

        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(normalizedPhone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (forceResend && resendToken != null) {
            builder.setForceResendingToken(resendToken!!)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    BackHandler(enabled = verificationId != null && !isLoading) {
        verificationId = null
        otpInput = ""
        infoMessage = null
        errorMessage = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Text(
                        text = if (isArabic) "جمهورية السودان 🇸🇩" else "Republic of Sudan 🇸🇩",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                OutlinedButton(
                    onClick = onToggleLanguage,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("auth_language_toggle")
                ) {
                    Icon(Icons.Default.Language, contentDescription = strings.languageLabel, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isArabic) "English" else "العربية")
                }
            }

            SandboxModeBanner(strings.sandboxBanner)

            // Clean Blue Cover Card ("جي كاش" in Blue + J-CASH emblem only)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, BrandRoyalBlue.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_jcash_blue_cover_1796038196303),
                    contentDescription = "جي كاش J-CASH Cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Text(
                text = strings.welcomeSubtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Phone-Only Login / Register Mode Switcher
            TabRow(selectedTabIndex = authTab) {
                Tab(
                    selected = authTab == 0,
                    onClick = {
                        authTab = 0
                        verificationId = null
                        otpInput = ""
                        errorMessage = null
                        infoMessage = null
                    },
                    text = { Text(strings.loginTabLabel, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("auth_tab_login")
                )
                Tab(
                    selected = authTab == 1,
                    onClick = {
                        authTab = 1
                        verificationId = null
                        otpInput = ""
                        errorMessage = null
                        infoMessage = null
                    },
                    text = { Text(strings.registerTabLabel, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("auth_tab_register")
                )
            }

            if (authTab == 1) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(strings.fullNameLabel) },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    enabled = verificationId == null && !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_fullname_input")
                )
            }

            OutlinedTextField(
                value = phoneInput,
                onValueChange = { phoneInput = it },
                label = { Text(strings.sudanPhoneLabel) },
                placeholder = { Text("+249912345678") },
                leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                enabled = verificationId == null && !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_phone_input")
            )

            if (authTab == 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pin = it },
                        label = { Text(strings.pinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        enabled = verificationId == null && !isLoading,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_pin_input")
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) confirmPin = it },
                        label = { Text(strings.confirmPinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        enabled = verificationId == null && !isLoading,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auth_confirm_pin_input")
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = acceptedTerms,
                        onCheckedChange = { acceptedTerms = it },
                        enabled = verificationId == null && !isLoading,
                        modifier = Modifier.testTag("accept_terms_checkbox")
                    )
                    Text(
                        text = strings.acceptTermsLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }

            AnimatedVisibility(visible = verificationId != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.otpVerificationTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedTextField(
                            value = otpInput,
                            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) otpInput = it },
                            label = { Text(strings.otpCodeLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("otp_code_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    verificationId = null
                                    otpInput = ""
                                    infoMessage = null
                                },
                                enabled = !isLoading
                            ) {
                                Text(if (isArabic) "تغيير الرقم" else "Change Number")
                            }
                            TextButton(
                                onClick = { startPhoneVerification(forceResend = true) },
                                enabled = !isLoading && resendSeconds == 0
                            ) {
                                Text(
                                    if (resendSeconds > 0) "${strings.resendOtpLabel} (${resendSeconds}s)"
                                    else strings.resendOtpLabel
                                )
                            }
                        }
                    }
                }
            }

            if (infoMessage != null) {
                Surface(
                    color = EmeraldPrimary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = infoMessage!!,
                        color = EmeraldPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            if (verificationId == null) {
                Button(
                    onClick = { startPhoneVerification(forceResend = false) },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("send_otp_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Sms, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(strings.sendOtpLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(
                    onClick = {
                        val verId = verificationId ?: return@Button
                        if (otpInput.length != 6) {
                            errorMessage = if (isArabic) "أدخل رمز التحقق المكون من 6 أرقام" else "Enter the 6-digit SMS OTP code"
                        } else {
                            val credential = PhoneAuthProvider.getCredential(verId, otpInput)
                            signInWithPhoneCredential(credential)
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("verify_otp_signin_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (authTab == 1) strings.verifyAndActivate else strings.verifyAndSignIn,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Security Highlights Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FeatureHighlightRow(
                        icon = Icons.Default.PhoneAndroid,
                        title = if (isArabic) "دخول وتسجيل برقم الهاتف السوداني (+249) و OTP فقط" else "Phone-Only (+249) Auth & SMS OTP — No Email Needed"
                    )
                    FeatureHighlightRow(
                        icon = Icons.Default.Badge,
                        title = if (isArabic) "توليد رقم محفظة فريد JC-XXXXXX فور التحقق الأول" else "Instant Unique JC-XXXXXX Wallet ID on First Verification"
                    )
                    FeatureHighlightRow(
                        icon = Icons.Default.Fingerprint,
                        title = if (isArabic) "حماية بالبصمة المشفرة ورمز سري PIN" else "Biometric Protection & Salted Wallet PIN"
                    )
                }
            }

            Text(
                text = strings.phoneAuthNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "${strings.developerArabic} • ${strings.copyrightLabel}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FeatureHighlightRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(EmeraldPrimary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
        }
        Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun WalletOnboardingScreen(
    verifiedPhone: String?,
    busy: Boolean,
    feedbackMessage: String?,
    onCreateWallet: (fullName: String, phone: String, pin: String) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    var fullName by remember { mutableStateOf("") }
    val initialPhone = verifiedPhone?.takeIf { it.isNotBlank() } ?: "+249"
    var phone by remember { mutableStateOf(initialPhone) }
    val isPhoneAlreadyVerified = !verifiedPhone.isNullOrBlank() && SecurityUtils.isValidSudanesePhone(verifiedPhone)
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var acceptedTerms by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            JCASHBrandLogo(lightOnDark = false)
            TextButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("onboarding_signout_button")
            ) {
                Text(strings.signOutLabel)
            }
        }

        SandboxModeBanner(strings.sandboxBanner)

        Text(
            text = strings.createAccountTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = fullName,
            onValueChange = { fullName = it },
            label = { Text(strings.fullNameLabel) },
            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_fullname_input")
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { if (!isPhoneAlreadyVerified) phone = it },
            readOnly = isPhoneAlreadyVerified,
            label = { Text(strings.sudanPhoneLabel) },
            placeholder = { Text("+249912345678") },
            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
            trailingIcon = {
                if (isPhoneAlreadyVerified) {
                    Icon(Icons.Default.Verified, contentDescription = "Verified", tint = EmeraldPrimary)
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_phone_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = pin,
                onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pin = it },
                label = { Text(strings.pinLabel) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("onboarding_pin_input")
            )
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) confirmPin = it },
                label = { Text(strings.confirmPinLabel) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("onboarding_confirm_pin_input")
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Checkbox(
                checked = acceptedTerms,
                onCheckedChange = { acceptedTerms = it },
                modifier = Modifier.testTag("accept_terms_checkbox")
            )
            Text(
                text = strings.acceptTermsLabel,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 6.dp)
            )
        }

        val displayErr = localError ?: feedbackMessage
        if (displayErr != null) {
            Text(
                text = displayErr,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Button(
            onClick = {
                when {
                    fullName.trim().length < 2 -> localError = if (strings.isArabic) "يرجى إدخال الاسم الكامل" else "Enter your full name"
                    !SecurityUtils.isValidSudanesePhone(phone) -> localError = if (strings.isArabic) "رقم الهاتف السوداني غير صحيح" else "Invalid Sudanese phone number"
                    pin.length != 4 -> localError = if (strings.isArabic) "الرقم السري يجب أن يكون 4 أرقام" else "PIN must be 4 digits"
                    pin != confirmPin -> localError = if (strings.isArabic) "الرقم السري غير متطابق" else "PINs do not match"
                    !acceptedTerms -> localError = if (strings.isArabic) "يجب الموافقة على الشروط والأحكام" else "You must accept the Terms & Conditions"
                    else -> {
                        localError = null
                        onCreateWallet(fullName, phone, pin)
                    }
                }
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("activate_wallet_button"),
            shape = RoundedCornerShape(16.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.VerifiedUser, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.verifyAndActivate, fontWeight = FontWeight.Bold)
            }
        }
    }
}
