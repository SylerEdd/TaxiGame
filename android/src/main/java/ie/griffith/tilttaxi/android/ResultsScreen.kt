package ie.griffith.tilttaxi.android

import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun ResultsScreen(
    summary: Bundle,
    onPlayAgain: () -> Unit,
    onHome: () -> Unit,
    onDifficulty: () -> Unit
){
    val context = LocalContext.current
    val score = summary.getInt(AndroidLauncher.RESULT_SCORE)
    val pickedUp = summary.getInt(AndroidLauncher.RESULT_PICKED_UP)
    val droppedOff = summary.getInt(AndroidLauncher.RESULT_DROPPED_OFF)
    val rating = summary.getInt(AndroidLauncher.RESULT_SATISFACTION, -1)

    val satisfaction = if(rating >= 0) "$rating%" else "-"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ){
        Text("Run results", style = MaterialTheme.typography.headlineMedium)

        ElevatedCard(modifier = Modifier.fillMaxWidth()){
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ){
                Text("Score $score", style = MaterialTheme.typography.headlineSmall)
                Text("Passengers picked up: $pickedUp")
                Text("Passengers dropped off: $droppedOff")
                Text("Passenger satisfaction: $satisfaction")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)){
            Button(onClick = onPlayAgain, modifier = Modifier.weight(1f)){
                Text("Play Again")
            }
            OutlinedButton(onClick = onHome, modifier = Modifier.weight(1f)){
                Text("Home")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)){
            OutlinedButton(onClick = onDifficulty, modifier = Modifier.weight(1f)){
                Text("Change Difficulty")
            }
            OutlinedButton(
                onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply{
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "City Taxi - Score: $score. Fares completed: $droppedOff."
                        )
                    }
                    context.startActivity(Intent.createChooser(share, "Share result"))
                },
                modifier = Modifier.weight(1f)
            ){
                Text("Share Result")
            }
        }
    }
}
