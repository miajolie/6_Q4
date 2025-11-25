package com.example.a6_q4

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
//New Imports
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.*

class MainActivity : ComponentActivity(), SensorEventListener {
    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null

    private var ballX = mutableStateOf(100f)
    private var ballY = mutableStateOf(100f)
    var tiltX = mutableStateOf(0f)
    var tiltY = mutableStateOf(0f)
    private var score = mutableStateOf(0)
    private var gameWon = mutableStateOf(false)
    private var collisionDetected = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        setContent {
            TiltBallTheme {
                GameScreen(
                    ballX = ballX.value,
                    ballY = ballY.value,
                    score = score.value,
                    gameWon = gameWon.value,
                    collisionDetected = collisionDetected.value,
                    onRestart = { restartGame() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        accelerometer?.also { sensor ->
            sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            // Get tilt values (reversed for intuitive movement)
            tiltX.value = -event.values[0] // Left/Right tilt
            tiltY.value = event.values[1]  // Forward/Backward tilt
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun restartGame() {
        ballX.value = 100f
        ballY.value = 100f
        score.value = 0
        gameWon.value = false
        collisionDetected.value = false
    }

    fun updateBallPosition(newX: Float, newY: Float) {
        ballX.value = newX
        ballY.value = newY
    }

    fun updateScore(newScore: Int) {
        score.value = newScore
    }

    fun setGameWon() {
        gameWon.value = true
    }

    fun triggerCollision() {
        collisionDetected.value = true
    }

    fun clearCollision() {
        collisionDetected.value = false
    }
}

data class Wall(val rect: Rect, val color: Color = Color(0xFF1E3A8A))
data class Coin(val x: Float, val y: Float, var collected: Boolean = false)
data class Goal(val x: Float, val y: Float, val radius: Float = 40f)

@SuppressLint("ContextCastToActivity")
@Composable
fun GameScreen(
    ballX: Float,
    ballY: Float,
    score: Int,
    gameWon: Boolean,
    collisionDetected: Boolean,
    onRestart: () -> Unit
) {
    val activity = LocalContext.current as MainActivity

    // Game state
    var screenWidth by remember { mutableStateOf(0f) }
    var screenHeight by remember { mutableStateOf(0f) }
    val ballRadius = 25f
    var currentBallX by remember { mutableStateOf(ballX) }
    var currentBallY by remember { mutableStateOf(ballY) }

    // Coins
    val coins = remember {
        mutableStateListOf(
            Coin(300f, 300f),
            Coin(600f, 500f),
            Coin(900f, 300f),
            Coin(500f, 800f),
            Coin(800f, 1000f),
            Coin(300f, 1200f),
            Coin(700f, 1400f)
        )
    }

    // Goal
    val goal = remember { Goal(900f, 1600f) }

    // Walls - create a maze
    val walls = remember {
        listOf(
            // Outer walls
            Wall(Rect(0f, 0f, 50f, 1800f)), // Left
            Wall(Rect(950f, 0f, 1000f, 1800f)), // Right
            Wall(Rect(0f, 0f, 1000f, 50f)), // Top
            Wall(Rect(0f, 1750f, 1000f, 1800f)), // Bottom

            // Maze obstacles
            Wall(Rect(200f, 200f, 250f, 600f)),
            Wall(Rect(400f, 400f, 800f, 450f)),
            Wall(Rect(700f, 200f, 750f, 400f)),
            Wall(Rect(100f, 700f, 500f, 750f)),
            Wall(Rect(600f, 600f, 650f, 900f)),
            Wall(Rect(300f, 900f, 700f, 950f)),
            Wall(Rect(200f, 1100f, 250f, 1400f)),
            Wall(Rect(400f, 1200f, 800f, 1250f)),
            Wall(Rect(700f, 1400f, 750f, 1700f))
        )
    }

    // Collision flash effect
    val infiniteTransition = rememberInfiniteTransition(label = "collision")
    val collisionAlpha by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 0.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flash"
    )

    // Victory pulse
    val victoryPulse by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "victory"
    )

    // Game loop
    LaunchedEffect(Unit) {
        while (isActive) {
            if (!gameWon) {
                // Physics update
                val velocityX = activity.tiltX.value * 3f
                val velocityY = activity.tiltY.value * 3f

                var newX = currentBallX + velocityX
                var newY = currentBallY + velocityY

                // Screen boundaries
                newX = newX.coerceIn(ballRadius + 50f, screenWidth - ballRadius - 50f)
                newY = newY.coerceIn(ballRadius + 50f, screenHeight - ballRadius - 50f)

                // Check wall collisions
                var collided = false
                for (wall in walls) {
                    if (checkCircleRectCollision(newX, newY, ballRadius, wall.rect)) {
                        collided = true
                        // Simple collision response - stop movement
                        newX = currentBallX
                        newY = currentBallY
                        break
                    }
                }

                if (collided) {
                    activity.triggerCollision()
                } else {
                    activity.clearCollision()
                }

                // Check coin collection
                coins.forEachIndexed { index, coin ->
                    if (!coin.collected) {
                        val distance = sqrt((newX - coin.x).pow(2) + (newY - coin.y).pow(2))
                        if (distance < ballRadius + 20f) {
                            coins[index] = coin.copy(collected = true)
                            activity.updateScore(score + 10)
                        }
                    }
                }

                // Check goal
                val goalDistance = sqrt((newX - goal.x).pow(2) + (newY - goal.y).pow(2))
                if (goalDistance < ballRadius + goal.radius) {
                    activity.setGameWon()
                }

                currentBallX = newX
                currentBallY = newY
                activity.updateBallPosition(newX, newY)
            }

            delay(16) // ~60 FPS
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Game canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (collisionDetected) {
                        Color(0xFF4A0000).copy(alpha = collisionAlpha)
                    } else {
                        Color(0xFF0F172A)
                    }
                )
        ) {
            screenWidth = size.width
            screenHeight = size.height

            // Draw grid background
            val gridSpacing = 100f
            for (i in 0..(size.width / gridSpacing).toInt()) {
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(i * gridSpacing, 0f),
                    end = Offset(i * gridSpacing, size.height),
                    strokeWidth = 1f
                )
            }
            for (i in 0..(size.height / gridSpacing).toInt()) {
                drawLine(
                    color = Color.White.copy(alpha = 0.05f),
                    start = Offset(0f, i * gridSpacing),
                    end = Offset(size.width, i * gridSpacing),
                    strokeWidth = 1f
                )
            }

            // Draw goal
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF00FF88).copy(alpha = 0.6f),
                        Color(0xFF00FF88).copy(alpha = 0.2f),
                        Color.Transparent
                    ),
                    center = Offset(goal.x, goal.y),
                    radius = goal.radius * 2f
                ),
                radius = goal.radius * 2f,
                center = Offset(goal.x, goal.y)
            )

            drawCircle(
                color = Color(0xFF00FF88),
                radius = goal.radius,
                center = Offset(goal.x, goal.y)
            )

            drawCircle(
                color = Color.White,
                radius = goal.radius - 10f,
                center = Offset(goal.x, goal.y),
                style = Stroke(width = 3f)
            )

            // Draw walls
            walls.forEach { wall ->
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1E3A8A),
                            Color(0xFF3B82F6)
                        )
                    ),
                    topLeft = Offset(wall.rect.left, wall.rect.top),
                    size = Size(wall.rect.width, wall.rect.height)
                )

                // Wall border
                drawRect(
                    color = Color(0xFF60A5FA).copy(alpha = 0.5f),
                    topLeft = Offset(wall.rect.left, wall.rect.top),
                    size = Size(wall.rect.width, wall.rect.height),
                    style = Stroke(width = 2f)
                )
            }

            // Draw coins
            coins.forEach { coin ->
                if (!coin.collected) {
                    // Coin glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFD700).copy(alpha = 0.5f),
                                Color.Transparent
                            )
                        ),
                        radius = 30f,
                        center = Offset(coin.x, coin.y)
                    )

                    // Coin
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFD700),
                                Color(0xFFFFA500)
                            )
                        ),
                        radius = 20f,
                        center = Offset(coin.x, coin.y)
                    )

                    drawCircle(
                        color = Color(0xFFFFFFAA),
                        radius = 12f,
                        center = Offset(coin.x - 5f, coin.y - 5f)
                    )
                }
            }

            // Draw ball shadow
            drawCircle(
                color = Color.Black.copy(alpha = 0.3f),
                radius = ballRadius,
                center = Offset(currentBallX + 5f, currentBallY + 5f)
            )

            // Draw ball
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF6B6B),
                        Color(0xFFFF0000),
                        Color(0xFFAA0000)
                    ),
                    center = Offset(currentBallX - 8f, currentBallY - 8f)
                ),
                radius = ballRadius,
                center = Offset(currentBallX, currentBallY)
            )

            // Ball highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.6f),
                radius = 10f,
                center = Offset(currentBallX - 8f, currentBallY - 8f)
            )

            // Ball outline
            drawCircle(
                color = Color.White.copy(alpha = 0.3f),
                radius = ballRadius,
                center = Offset(currentBallX, currentBallY),
                style = Stroke(width = 2f)
            )
        }

        // UI Overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Score card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF1E293B).copy(alpha = 0.9f)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Score: $score",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD700)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = "Coins: ${coins.count { it.collected }}/${coins.size}",
                        fontSize = 18.sp,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Instructions
            if (score == 0 && !gameWon) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF1E293B).copy(alpha = 0.8f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "🎮 Tilt your phone to move the ball\n⭐ Collect coins and reach the goal!",
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Victory screen
        if (gameWon) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.padding(32.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF1E293B)
                    ),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "🎉",
                            fontSize = (60 * victoryPulse).sp
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "YOU WIN!",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00FF88)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "Final Score: $score",
                            fontSize = 24.sp,
                            color = Color(0xFFFFD700)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Coins Collected: ${coins.count { it.collected }}/${coins.size}",
                            fontSize = 18.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        Button(
                            onClick = onRestart,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF00FF88)
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "PLAY AGAIN",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

fun checkCircleRectCollision(circleX: Float, circleY: Float, radius: Float, rect: Rect): Boolean {
    // Find the closest point on the rectangle to the circle
    val closestX = circleX.coerceIn(rect.left, rect.right)
    val closestY = circleY.coerceIn(rect.top, rect.bottom)

    // Calculate distance between circle center and closest point
    val distanceX = circleX - closestX
    val distanceY = circleY - closestY
    val distanceSquared = distanceX * distanceX + distanceY * distanceY

    // Check if distance is less than radius
    return distanceSquared < (radius * radius)
}

@Composable
fun TiltBallTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF00FF88),
            secondary = Color(0xFFFF6B6B)
        ),
        content = content
    )
}