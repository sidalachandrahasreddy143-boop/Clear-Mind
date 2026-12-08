package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.FirebaseBridgeAiRepository
import com.example.ai.SharedPrefsApiKeyStore
import com.example.ai.configureAppCheck
import com.example.auth.readUserPreferredLanguage
import com.example.auth.signOutUser
import com.example.data.FirestoreBridgeHistoryRepository
import com.example.ui.AuthScreen
import com.example.ui.BridgeRoute
import com.example.ui.BridgeViewModel
import com.example.ui.theme.BridgeTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            BridgeTheme {
                BridgeAppRoot()
            }
        }
    }
}

@Composable
fun BridgeAppRoot() {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    var profileDisplayName by remember { mutableStateOf(auth.currentUser?.displayName) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
            profileDisplayName = firebaseAuth.currentUser?.displayName
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = auth.currentUser
                profileDisplayName = auth.currentUser?.displayName
            }
        )
    } else {
        // Keying by user.uid ensures user-isolated ViewModel and Firestore listener teardown on sign-out/account switch.
        key(user.uid) {
            val firestoreDb = remember(user.uid) {
                FirebaseFirestore.getInstance(
                    appContext.getString(R.string.firestore_database_id)
                )
            }
            val preferredLanguage = remember(user.uid) {
                readUserPreferredLanguage(appContext, user.uid)
            }
            val apiKeyStore = remember(appContext) {
                SharedPrefsApiKeyStore(appContext)
            }
            val bridgeViewModel: BridgeViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        BridgeViewModel(
                            userId = user.uid,
                            aiRepository = FirebaseBridgeAiRepository(
                                apiKeyConfigProvider = { apiKeyStore.load(user.uid) }
                            ),
                            historyRepository = FirestoreBridgeHistoryRepository(
                                db = firestoreDb,
                                auth = auth
                            ),
                            apiKeyStore = apiKeyStore,
                            initialLanguage = preferredLanguage
                        )
                    }
                }
            )

            BridgeRoute(
                viewModel = bridgeViewModel,
                userDisplayName = profileDisplayName ?: user.displayName,
                userEmail = user.email,
                onSignOutClick = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = {
                            currentUser = auth.currentUser
                            profileDisplayName = auth.currentUser?.displayName
                        }
                    )
                }
            )
        }
    }
}
