package com.blez.caloriestracker.feature.extras.impl.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blez.caloriestracker.core.ui.PrimaryButton

/** What Gym Buddy does with Health Connect data; Health Connect opens this from its permission screen. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Column(
                Modifier.fillMaxSize().background(Color(0xFF121412)).safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Gym Buddy and Health Connect", color = Color(0xFFEEF2EA), fontSize = 24.sp)
                listOf(
                    "Gym Buddy reads steps, active calories, sleep, weight, heart rate and workouts so your calorie ring, readiness check and weight trend include what your watch or other apps recorded.",
                    "It writes your logged meals, water and workouts so other health apps can see them.",
                    "Everything stays on your phone. Gym Buddy has no account and no server, and never sends health data anywhere.",
                    "You can turn any permission off in Health Connect at any time, or switch sync off in Gym Buddy's settings.",
                ).forEach { Text(it, color = Color(0xFF9AA396), fontSize = 16.sp) }
                PrimaryButton("Close", { finish() })
            }
        }
    }
}
