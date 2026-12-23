
package com.example.pavantraders.ui.screens

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pavantraders.R
import com.example.pavantraders.data.database.User
import com.example.pavantraders.data.repository.AuthRepository
import com.example.pavantraders.data.repository.FirebaseOtpManager
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.launch

private val NavyBlue = Color(0xFF102A56)
private val Gold = Color(0xFFD6A83E)

private const val OWNER_RECOVERY_PHONE = "+919019696568"

@Composable
fun OwnerSetupScreen(
    repository: AuthRepository,
    onOwnerCreated: () -> Unit
) {
    var userId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    AuthPageLayout {
        Text(
            "Create Owner Account",
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = NavyBlue
        )

        Text(
            "Set up the first administrator account for your shop.",
            color = Color.Gray,
            fontSize = 13.sp
        )

        OutlinedTextField(
            value = userId,
            onValueChange = { userId = it },
            label = { Text("Owner User ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password (minimum 8 characters)") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        )

        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text("Confirm Password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        )

        if (errorMessage.isNotBlank()) {
            Text(
                errorMessage,
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp
            )
        }

        Button(
            onClick = {
                errorMessage = ""

                when {
                    userId.isBlank() -> {
                        errorMessage = "Please enter a User ID."
                    }

                    password.length < 8 -> {
                        errorMessage =
                            "Password must contain at least 8 characters."
                    }

                    password != confirmPassword -> {
                        errorMessage = "Passwords do not match."
                    }

                    else -> {
                        scope.launch {
                            isLoading = true

                            repository.createOwner(
                                userId = userId,
                                password = password
                            ).onSuccess {
                                onOwnerCreated()
                            }.onFailure {
                                errorMessage = it.message
                                    ?: "Unable to create Owner account."
                            }

                            isLoading = false
                        }
                    }
                }
            },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NavyBlue
            )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Text("CREATE OWNER ACCOUNT")
            }
        }
    }
}

@Composable
fun LoginScreen(
    repository: AuthRepository,
    onLoginSuccess: (User) -> Unit
) {
    var userId by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var showForgotPassword by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    if (showForgotPassword) {
        OwnerForgotPasswordScreen(
            repository = repository,
            onBackToLogin = {
                showForgotPassword = false
            }
        )
        return
    }

    AuthPageLayout {
        Text(
            "Welcome Back",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = NavyBlue
        )

        Text(
            "Login to manage your business",
            fontSize = 13.sp,
            color = Color.Gray
        )

        OutlinedTextField(
            value = userId,
            onValueChange = { userId = it },
            label = { Text("User ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password
            ),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            enabled = !isLoading
        )

        TextButton(
            onClick = {
                showForgotPassword = true
                errorMessage = ""
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text(
                "Forgot Password?",
                color = NavyBlue,
                fontWeight = FontWeight.Bold
            )
        }

        if (errorMessage.isNotBlank()) {
            Text(
                errorMessage,
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp
            )
        }

        Button(
            onClick = {
                errorMessage = ""

                if (userId.isBlank() || password.isBlank()) {
                    errorMessage = "Enter your User ID and password."
                } else {
                    scope.launch {
                        isLoading = true

                        // First try cloud owner authentication.
                        // This supports a new device without a local owner.
                        repository.loginOwnerWithCloud(
                            userId = userId.trim(),
                            password = password
                        ).onSuccess { owner ->

                            onLoginSuccess(owner)

                        }.onFailure { cloudError ->

                            // If cloud owner login fails, allow an
                            // existing local EMPLOYEE to log in.
                            // Do not allow a local OWNER to bypass
                            // Firebase membership verification.
                            repository.login(
                                userId = userId.trim(),
                                password = password
                            ).onSuccess { localUser ->

                                if (localUser.role == "EMPLOYEE") {
                                    onLoginSuccess(localUser)
                                } else {
                                    errorMessage = cloudError.message
                                        ?: "Owner cloud authentication failed."
                                }

                            }.onFailure { localError ->
                                errorMessage = cloudError.message
                                    ?: localError.message
                                            ?: "Login failed."
                            }
                        }

                        isLoading = false
                    }
                }
            },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NavyBlue
            )
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Text("LOGIN")
            }
        }
    }
}

@Composable
private fun OwnerForgotPasswordScreen(
    repository: AuthRepository,
    onBackToLogin: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity

    val otpManager = remember { FirebaseOtpManager() }
    val scope = rememberCoroutineScope()

    var ownerUserId by remember { mutableStateOf("") }
    var ownerDatabaseId by remember { mutableStateOf<Long?>(null) }

    var verificationId by remember { mutableStateOf<String?>(null) }

    var resendToken by remember {
        mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null)
    }

    var otp by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var otpSent by remember { mutableStateOf(false) }
    var otpVerified by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    var errorMessage by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }

    fun verifyCredential(credential: PhoneAuthCredential) {
        isLoading = true
        errorMessage = ""

        otpManager.verifyOtp(
            credential = credential,
            onSuccess = {
                otpVerified = true
                isLoading = false
                successMessage =
                    "Mobile number verified successfully."
            },
            onFailure = { message ->
                isLoading = false
                errorMessage = message
            }
        )
    }

    fun sendOwnerOtp(forceResend: Boolean = false) {
        if (activity == null) {
            errorMessage = "Unable to access Android Activity."
            return
        }

        isLoading = true
        errorMessage = ""
        successMessage = ""

        val callbacks =
            object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                override fun onVerificationCompleted(
                    credential: PhoneAuthCredential
                ) {
                    verifyCredential(credential)
                }

                override fun onVerificationFailed(
                    exception: FirebaseException
                ) {
                    isLoading = false
                    errorMessage = exception.localizedMessage
                        ?: "Unable to send OTP."
                }

                override fun onCodeSent(
                    id: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    verificationId = id
                    resendToken = token
                    otpSent = true
                    isLoading = false
                    successMessage =
                        "OTP sent to your registered mobile number."
                }
            }

        otpManager.sendOtp(
            activity = activity,
            phoneNumber = OWNER_RECOVERY_PHONE,
            callbacks = callbacks,
            resendToken = if (forceResend) resendToken else null
        )
    }

    AuthPageLayout {
        Text(
            "Owner Password Recovery",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = NavyBlue
        )

        Text(
            "Verify your registered mobile number to reset the Owner password.",
            fontSize = 13.sp,
            color = Color.Gray
        )

        if (!otpSent) {
            OutlinedTextField(
                value = ownerUserId,
                onValueChange = { ownerUserId = it },
                label = { Text("Owner User ID") },
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    errorMessage = ""
                    successMessage = ""

                    if (ownerUserId.isBlank()) {
                        errorMessage =
                            "Please enter Owner User ID."
                    } else {
                        scope.launch {
                            isLoading = true

                            repository.getOwnerIdByUserId(
                                ownerUserId
                            ).onSuccess { id ->
                                ownerDatabaseId = id
                                sendOwnerOtp()
                            }.onFailure {
                                isLoading = false
                                errorMessage = it.message
                                    ?: "Owner account not found."
                            }
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NavyBlue
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White
                    )
                } else {
                    Text("SEND OTP")
                }
            }
        }

        if (otpSent && !otpVerified) {
            Text(
                "Enter the OTP sent to your registered mobile number.",
                fontSize = 13.sp,
                color = NavyBlue
            )

            OutlinedTextField(
                value = otp,
                onValueChange = {
                    otp = it.filter { char ->
                        char.isDigit()
                    }.take(6)
                },
                label = { Text("6-digit OTP") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number
                ),
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val id = verificationId

                    if (otp.length != 6) {
                        errorMessage =
                            "Enter the valid 6-digit OTP."
                    } else if (id == null) {
                        errorMessage =
                            "Please request OTP again."
                    } else {
                        verifyCredential(
                            otpManager.getCredential(id, otp)
                        )
                    }
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NavyBlue
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White
                    )
                } else {
                    Text("VERIFY OTP")
                }
            }

            TextButton(
                onClick = {
                    sendOwnerOtp(forceResend = true)
                },
                enabled = !isLoading
            ) {
                Text("Resend OTP", color = NavyBlue)
            }
        }

        if (otpVerified) {
            Text(
                "Mobile number verified. Set your new password.",
                color = Color(0xFF16813D),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )

            OutlinedTextField(
                value = newPassword,
                onValueChange = { newPassword = it },
                label = { Text("New Password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password
                ),
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                label = { Text("Confirm New Password") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password
                ),
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    errorMessage = ""
                    successMessage = ""

                    when {
                        newPassword.length < 8 -> {
                            errorMessage =
                                "Password must contain at least 8 characters."
                        }

                        newPassword != confirmPassword -> {
                            errorMessage =
                                "Passwords do not match."
                        }

                        ownerDatabaseId == null -> {
                            errorMessage =
                                "Owner account information is missing."
                        }

                        else -> {
                            scope.launch {
                                isLoading = true

                                repository.resetOwnerPassword(
                                    ownerUserId = ownerDatabaseId!!,
                                    newPassword = newPassword
                                ).onSuccess {
                                    otpManager.signOut()
                                    successMessage =
                                        "Owner password changed successfully. Please login."
                                    onBackToLogin()
                                }.onFailure {
                                    errorMessage = it.message
                                        ?: "Unable to reset password."
                                }

                                isLoading = false
                            }
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NavyBlue
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White
                    )
                } else {
                    Text("RESET OWNER PASSWORD")
                }
            }
        }

        if (errorMessage.isNotBlank()) {
            Text(
                errorMessage,
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp
            )
        }

        if (successMessage.isNotBlank()) {
            Text(
                successMessage,
                color = Color(0xFF16813D),
                fontSize = 13.sp
            )
        }

        TextButton(
            onClick = {
                otpManager.signOut()
                onBackToLogin()
            },
            enabled = !isLoading
        ) {
            Text("BACK TO LOGIN", color = NavyBlue)
        }
    }
}

@Composable
private fun AuthPageLayout(
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF3F5F9))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(
                id = R.drawable.pavan_traders_login_banner
            ),
            contentDescription = "PAVAN TRADER'S Shop Banner",
            modifier = Modifier
                .fillMaxWidth()
                .height(125.dp),
            contentScale = ContentScale.Crop
        )

        Spacer(modifier = Modifier.height(18.dp))

        Image(
            painter = painterResource(
                id = R.drawable.pavan_traders_logo
            ),
            contentDescription = "PAVAN TRADER'S Logo",
            modifier = Modifier.size(105.dp),
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            "PAVAN TRADER'S",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = NavyBlue
        )

        Text(
            "APMC YARD, VIJAYAPUR",
            fontSize = 12.sp,
            color = Gold,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(22.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.White
            ),
            elevation = CardDefaults.cardElevation(
                defaultElevation = 4.dp
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            "PAVAN TRADER'S • Business Management",
            fontSize = 11.sp,
            color = Color.Gray
        )
    }
}
