package com.purelift.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purelift.app.ui.theme.PureLiftTheme

class HealthConnectRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PureLiftTheme(darkTheme = true) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            "PureLift & Health Connect",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "PureLift is a local-first, private workout tracker with zero cloud accounts or social features. " +
                                "It uses Android Health Connect solely on your device to:\n\n" +
                                "• Write completed strength workouts (including warm-up and cool-down duration, calories, and Galaxy Watch Ultra heart rate).\n" +
                                "• Read bodyweight and body fat % from Health Connect / Samsung Health into your Body Metrics charts.\n" +
                                "• Write bodyweight entries you log in PureLift back to Health Connect.\n\n" +
                                "No health data ever leaves your device or is sent to any third party.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Button(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}
