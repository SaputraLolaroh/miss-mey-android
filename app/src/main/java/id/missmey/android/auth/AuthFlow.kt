package id.missmey.android.auth

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import id.missmey.android.MissMeyWorkspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MissMeyRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(SessionStore.read(context)) }
    var staffName by remember { mutableStateOf("") }
    var staffRole by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(token != null) }
    var sessionError by remember { mutableStateOf<String?>(null) }
    var retryVersion by remember { mutableIntStateOf(0) }

    LaunchedEffect(token, retryVersion) {
        if (token == null) {
            checking = false
            sessionError = null
        } else {
            checking = true
            try {
                val result = withContext(Dispatchers.IO) { MobileApi.me(token!!) }
                staffName = result.getJSONObject("staff").optString("displayName")
                staffRole = result.getJSONObject("staff").optString("role")
                sessionError = null
            } catch (error: MobileApiException) {
                if (error.statusCode == 401) {
                    SessionStore.clear(context)
                    token = null
                } else {
                    sessionError = error.message
                }
            } catch (_: Exception) {
                sessionError = "Tidak dapat terhubung ke server. Periksa koneksi internet."
            } finally {
                checking = false
            }
        }
    }

    when {
        checking -> AuthMessage("Memeriksa sesi Miss Mey…", loading = true)
        token != null && sessionError != null -> AuthMessage(
            message = sessionError!!,
            actionLabel = "Coba lagi",
            onAction = { checking = true; sessionError = null; retryVersion++ },
            secondaryLabel = "Keluar",
            onSecondary = { val current = token; scope.launch { if (current != null) withContext(Dispatchers.IO) { runCatching { MobileApi.logout(current) } }; SessionStore.clear(context); token = null } }
        )
        token != null -> MissMeyWorkspace(staffName = staffName, staffRole = staffRole, token = token!!, onLogout = {
            val current = token
            scope.launch {
                if (current != null) withContext(Dispatchers.IO) { runCatching { MobileApi.logout(current) } }
                SessionStore.clear(context)
                token = null
                staffName = ""
                staffRole = ""
            }
        })
        else -> LoginScreen(onLogin = { username, password, onResult ->
            scope.launch {
                onResult(null, true)
                try {
                    val result = withContext(Dispatchers.IO) {
                        MobileApi.login(username, password, "${Build.MANUFACTURER} ${Build.MODEL}".take(100))
                    }
                    val newToken = result.getString("token")
                    SessionStore.save(context, newToken)
                    staffName = result.getJSONObject("staff").optString("displayName")
                    staffRole = result.getJSONObject("staff").optString("role")
                    token = newToken
                    onResult(null, false)
                } catch (error: Exception) {
                    onResult(error.message ?: "Login belum berhasil. Coba kembali.", false)
                }
            }
        })
    }
}

@Composable
private fun LoginScreen(onLogin: (String, String, (String?, Boolean) -> Unit) -> Unit) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Miss Mey BMS", style = MaterialTheme.typography.headlineMedium)
        Text("Masuk ke aplikasi manajemen bakehouse", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; message = null },
                    label = { Text("Nama pengguna") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; message = null },
                    label = { Text("Kata sandi") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading
                )
                if (message != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(message!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        onLogin(username.trim(), password) { error, busy ->
                            message = error
                            loading = busy
                            if (!busy && error == null) password = ""
                        }
                    },
                    enabled = !loading && username.trim().length >= 3 && password.length >= 12,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (loading) CircularProgressIndicator()
                    else Text("Masuk")
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Gunakan akun staf Miss Mey yang sama dengan website. Kata sandi tidak disimpan di perangkat.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
private fun AuthMessage(
    message: String,
    loading: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null
) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        if (loading) CircularProgressIndicator()
        Text(message, style = MaterialTheme.typography.bodyLarge)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(12.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
        if (secondaryLabel != null && onSecondary != null) {
            Button(onClick = onSecondary) { Text(secondaryLabel) }
        }
    }
}
