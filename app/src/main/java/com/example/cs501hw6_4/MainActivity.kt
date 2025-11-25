package com.example.cs501hw6_4

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    TiltMazeGame()
                }
            }
        }
    }
}

@Composable
fun TiltMazeGame() {
    val context = LocalContext.current

    // Game State Variables
    var tiltInput by remember { mutableStateOf(Offset.Zero) }
    var currentPos by remember { mutableStateOf(Offset(100f, 100f)) }
    var currentVelocity by remember { mutableStateOf(Offset.Zero) }
    var screenSize by remember { mutableStateOf(IntSize.Zero) }

    // Visual Settings
    val ballSize = 50f
    val ballColor = Color.Red
    val wallColor = Color.Black

    // Create the Maze Walls (Simple layout)
    val mazeWalls = remember {
        listOf(
            // Top horizontal bar
            Rect(Offset(0f, 400f), Size(600f, 50f)),
            // Bottom horizontal bar
            Rect(Offset(400f, 1200f), Size(600f, 50f)),
            // Middle vertical bar
            Rect(Offset(600f, 400f), Size(50f, 500f))
        )
    }

    // Setup the Sensor Helper
    val gyroListener = remember {
        TiltListener(context) { x, y ->
            tiltInput = Offset(x, y)
        }
    }

    // Start/Stop sensor when app opens/closes
    DisposableEffect(Unit) {
        gyroListener.register()
        onDispose { gyroListener.unregister() }
    }

    // Game Loop: Updates every frame
    LaunchedEffect(screenSize) {
        var lastTime = 0L
        while (true) {
            val frameTime = withFrameNanos { it }
            // Calculate time difference (delta time)
            val dt = if (lastTime == 0L) 0.016f else ((frameTime - lastTime) / 1_000_000_000f).coerceAtMost(0.05f)
            lastTime = frameTime

            if (screenSize != IntSize.Zero) {
                // 1. Update Velocity based on Tilt
                // Multiplier 150f determines speed
                var newVel = currentVelocity + tiltInput * 150f * dt

                // 2. Add Friction (0.95 means it slows down slightly over time)
                newVel *= 0.95f

                // 3. Calculate potential new position
                var newPos = currentPos + newVel

                // 4. Check for Collisions (Walls & Screen Edges)
                val result = checkCollision(
                    proposedPos = newPos,
                    currentPos = currentPos,
                    velocity = newVel,
                    radius = ballSize,
                    screen = screenSize.toSize(),
                    walls = mazeWalls
                )

                // 5. Apply changes
                currentPos = result.first
                currentVelocity = result.second
            }
        }
    }

    // Draw the UI
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { screenSize = it }
        ) {
            // Draw all walls
            mazeWalls.forEach { rect ->
                drawRect(
                    color = wallColor,
                    topLeft = Offset(rect.left, rect.top),
                    size = Size(rect.width, rect.height)
                )
            }

            // Draw the player ball
            drawCircle(
                color = ballColor,
                radius = ballSize,
                center = currentPos
            )
        }

        // Simple instructions at top
        Text(
            text = "Tilt Phone to Move",
            modifier = Modifier.align(Alignment.TopCenter),
            style = MaterialTheme.typography.headlineSmall
        )
    }
}

// Logic to keep ball inside screen and bounce off walls
private fun checkCollision(
    proposedPos: Offset,
    currentPos: Offset,
    velocity: Offset,
    radius: Float,
    screen: Size,
    walls: List<Rect>
): Pair<Offset, Offset> {
    var pos = proposedPos
    var vel = velocity

    // Check Left/Right edges
    if (pos.x - radius < 0f) {
        pos = Offset(radius, pos.y)
        vel = Offset(-vel.x * 0.5f, vel.y) // Bounce
    } else if (pos.x + radius > screen.width) {
        pos = Offset(screen.width - radius, pos.y)
        vel = Offset(-vel.x * 0.5f, vel.y)
    }

    // Check Top/Bottom edges
    if (pos.y - radius < 0f) {
        pos = Offset(pos.x, radius)
        vel = Offset(vel.x, -vel.y * 0.5f)
    } else if (pos.y + radius > screen.height) {
        pos = Offset(pos.x, screen.height - radius)
        vel = Offset(vel.x, -vel.y * 0.5f)
    }

    // Check Obstacles
    for (wall in walls) {
        if (isTouching(pos, radius, wall)) {
            // If we hit a wall, reset position to previous (stop movement)
            // and reverse velocity slightly to simulate a "thud"
            pos = currentPos
            vel = Offset(-vel.x * 0.3f, -vel.y * 0.3f)
        }
    }

    return pos to vel
}

// Helper to calculate distance between circle center and rectangle
private fun isTouching(center: Offset, radius: Float, rect: Rect): Boolean {
    val testX = center.x.coerceIn(rect.left, rect.right)
    val testY = center.y.coerceIn(rect.top, rect.bottom)
    val distX = center.x - testX
    val distY = center.y - testY
    return (distX * distX + distY * distY) <= (radius * radius)
}

// Class to handle Sensor logic
class TiltListener(
    private val context: Context,
    private val onSensorChanged: (Float, Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    // Required: Use Gyroscope sensor
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    fun register() {
        if (gyroSensor != null) {
            sensorManager.registerListener(this, gyroSensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            Toast.makeText(context, "Gyroscope missing!", Toast.LENGTH_SHORT).show()
        }
    }

    fun unregister() {
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return

        // Map sensor data to x/y coordinates
        // Index 0 is X-axis rotation, Index 1 is Y-axis rotation
        val xVal = -event.values[1]
        val yVal = event.values[0]
        onSensorChanged(xVal, yVal)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
    }
}