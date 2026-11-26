package com.ugelaa.monitoreo.ui.theme.login

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SecurityUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.ugelaa.monitoreo.R
import com.ugelaa.monitoreo.data.RetrofitClient
import com.ugelaa.monitoreo.model.LoginRequest
import com.ugelaa.monitoreo.ui.theme.AsideFondo
import com.ugelaa.monitoreo.ui.theme.AzulPrincipal
import com.ugelaa.monitoreo.ui.theme.GrisTexto
import com.ugelaa.monitoreo.utils.SessionManager
import kotlinx.coroutines.launch
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(navController: NavController) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val focusManager = LocalFocusManager.current

    val versionInstaladaStr = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
    } catch (e: PackageManager.NameNotFoundException) {
        "1.0"
    }

    var usuarioInput by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    // Variables del Guardián de Actualizaciones
    var mostrarDialogoActualizacion by remember { mutableStateOf(false) }
    var versionServidor by remember { mutableStateOf("") }
    var urlDescarga by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()

    // Verificador Automático de Versión al Iniciar
    LaunchedEffect(Unit) {
        try {
            val response = RetrofitClient.apiService.verificarActualizacion()
            if (response.isSuccessful && response.body() != null) {
                val listaActualizaciones = response.body()!!

                // Filtra la que tiene estado = "1" (activo) o toma la última de la lista
                val actualizacionBd = listaActualizaciones.firstOrNull { it.estado == "1" || it.estado == "1.0" } ?: listaActualizaciones.lastOrNull()

                if (actualizacionBd != null && actualizacionBd.version_actual != versionInstaladaStr) {
                    versionServidor = actualizacionBd.version_actual
                    // 👇 Capturamos la nueva URL generada por el asset('storage/...') de Laravel
                    urlDescarga = actualizacionBd.url_descarga ?: actualizacionBd.url ?: ""
                    mostrarDialogoActualizacion = true
                }
            }
        } catch (e: Exception) {
            // Falla silenciosa si no hay internet o servidor caído
        }
    }

    val realizarLogin = {
        focusManager.clearFocus()
        scope.launch {
            isLoading = true
            errorMessage = ""

            try {
                val request = LoginRequest(
                    nickname = usuarioInput.trim(),
                    password = password
                )

                val response = RetrofitClient.apiService.login(request)

                if (response.isSuccessful && response.body() != null) {
                    val loginResponse = response.body()!!

                    if (loginResponse.success) {
                        val tipoId = loginResponse.usuario.tipoUsuario_id

                        // Permite el ingreso si el ID es 1, 2 o 6
                        if (tipoId == 1 || tipoId == 2 || tipoId == 6) {
                            val nombreReal = loginResponse.usuario.nombre_completo
                            val nicknameReal = loginResponse.usuario.nickname
                            val dniReal = loginResponse.usuario.dni.orEmpty()
                            val tokenSanctum = loginResponse.token

                            sessionManager.guardarSesion(
                                token = tokenSanctum,
                                nombre = nombreReal,
                                nickname = nicknameReal,
                                dni = dniReal
                            )

                            navController.navigate("home_monitoreo/$nombreReal/$nicknameReal") {
                                popUpTo("login_screen") { inclusive = true }
                            }
                        } else {
                            errorMessage = "Acceso denegado: Tu rol actual no está autorizado para usar la aplicación móvil."
                        }
                    } else {
                        errorMessage = loginResponse.message
                    }
                } else {
                    val errorBodyStr = try {
                        response.errorBody()?.string()
                    } catch (e: Exception) {
                        null
                    }

                    var parsedMessage = "Error de servidor (HTTP ${response.code()})"

                    if (!errorBodyStr.isNullOrEmpty()) {
                        try {
                            val jsonObject = JSONObject(errorBodyStr)
                            if (jsonObject.has("message")) {
                                parsedMessage = jsonObject.getString("message")
                            }
                        } catch (e: Exception) {}
                    }
                    errorMessage = parsedMessage
                }
            } catch (e: Exception) {
                errorMessage = "Error de red. Verifica tu conexión a internet."
                e.printStackTrace()
            } finally {
                isLoading = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.fondo_1),
            contentDescription = "Fondo de red abstracta",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_ugelaa_2),
                    contentDescription = "Logo UGELAA",
                    modifier = Modifier.fillMaxWidth(0.65f).padding(bottom = 36.dp),
                    contentScale = ContentScale.Fit
                )

                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 32.dp, vertical = 40.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "SIMOPLAN",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 26.sp,
                            color = AsideFondo,
                            letterSpacing = 0.5.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Sistema de Monitoreo y Seguimiento de Planes de Visita",
                            color = GrisTexto,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(36.dp))

                        OutlinedTextField(
                            value = usuarioInput,
                            onValueChange = { usuarioInput = it },
                            label = { Text("Usuario", color = GrisTexto) },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = AzulPrincipal) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AzulPrincipal,
                                focusedLabelColor = AzulPrincipal,
                                cursorColor = AzulPrincipal,
                                unfocusedBorderColor = GrisTexto.copy(alpha = 0.2f),
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            )
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Contraseña", color = GrisTexto) },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = AzulPrincipal) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(16.dp),
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { realizarLogin() }),
                            trailingIcon = {
                                val image = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff
                                IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = !isLoading) {
                                    Icon(imageVector = image, contentDescription = "Ver contraseña", tint = GrisTexto.copy(alpha = 0.6f))
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AzulPrincipal,
                                focusedLabelColor = AzulPrincipal,
                                cursorColor = AzulPrincipal,
                                unfocusedBorderColor = GrisTexto.copy(alpha = 0.2f),
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            )
                        )

                        Spacer(modifier = Modifier.height(40.dp))

                        Button(
                            onClick = { realizarLogin() },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AzulPrincipal),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !isLoading
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = Color.White,
                                    strokeWidth = 3.dp
                                )
                            } else {
                                Text(
                                    text = "INGRESAR",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }
                }

                if (errorMessage.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Surface(
                        color = Color(0xFFCACFF5),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = Color(0xFFD32F2F),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = errorMessage,
                                color = Color(0xFFD32F2F),
                                textAlign = TextAlign.Start,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                Text(
                    text = "UGEL Alto Amazonas - Versión Local: $versionInstaladaStr",
                    color = GrisTexto,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Modal de Actualización Obligatoria
        if (mostrarDialogoActualizacion) {
            AlertDialog(
                onDismissRequest = { /* Bloqueado intencionalmente */ },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SecurityUpdate, contentDescription = null, tint = AzulPrincipal, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Actualización Requerida", color = AsideFondo, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    }
                },
                text = {
                    Column {
                        Text(
                            text = "Existe una nueva versión de SIMOPLAN ($versionServidor) disponible. Debes actualizar la aplicación para continuar trabajando sin errores.",
                            fontSize = 15.sp, color = GrisTexto, lineHeight = 22.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (urlDescarga.isBlank()) {
                                Toast.makeText(context, "Error: El servidor no envió el enlace de descarga.", Toast.LENGTH_LONG).show()
                            } else {
                                // 👇 Usa la URL directa. Laravel ya proporciona el link completo.
                                val urlCompleta = if (urlDescarga.startsWith("http")) urlDescarga else "https://simoplan.ugelaa.gob.pe/" + urlDescarga

                                try {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlCompleta))
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AzulPrincipal),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("DESCARGAR AHORA", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                },
                containerColor = Color.White,
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 8.dp
            )
        }
    }
}