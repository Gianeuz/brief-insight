// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.ui.health

import android.os.Bundle
import androidx.compose.ui.res.painterResource
import com.kakao.taxi.R
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Required by Health Connect:
 * - Android 13 and below: launched via ACTION_SHOW_PERMISSIONS_RATIONALE
 * - Android 14+: launched via the activity-alias with VIEW_PERMISSION_USAGE
 *
 * Shows a simple privacy policy explaining how NowBrief uses health data.
 * Without this activity properly implemented, HC won't show NowBrief in its
 * "App permissions" list on any Android version.
 */
class HealthConnectPermissionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .padding(24.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "NowBrief — Health Data",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "How NowBrief uses your health data",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Text(
                            text = "NowBrief reads the following data from Health Connect to show you a personalised daily brief:",
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )

                        listOf(
                            R.drawable.ic_brief_steps to "Steps — to show your daily step count and distance",
                            R.drawable.ic_brief_sleep to "Sleep — to show sleep duration and stages (deep/REM/light)",
                            R.drawable.ic_brief_heart to "Heart Rate — to show resting, current, and max BPM",
                            R.drawable.ic_brief_active to "Exercise — to show active time from recorded sessions",
                            R.drawable.ic_brief_calories to "Calories — to show active calories burned",
                            R.drawable.ic_brief_distance to "Distance — distance reported by your health apps",
                            R.drawable.ic_brief_oxygen to "Blood Oxygen (SpO₂) — to show oxygen saturation"
                        ).forEach { (icon, item) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(painterResource(icon), null, Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary)
                                Text(item, fontSize = 14.sp, lineHeight = 20.sp)
                            }
                        }

                        HorizontalDivider()

                        Text(
                            text = "Data privacy",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        Text(
                            text = "• All health data is read locally on your device only\n" +
                                   "• No health data is uploaded to any server\n" +
                                   "• Data helps populate your brief, health cards and Vitals tab\n" +
                                   "• NowBrief never writes health data to Health Connect\n" +
                                   "• You can revoke access at any time in Health Connect settings",
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )

                        Button(
                            onClick = { finish() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Got it")
                        }
                    }
                }
            }
        }
    }
}
