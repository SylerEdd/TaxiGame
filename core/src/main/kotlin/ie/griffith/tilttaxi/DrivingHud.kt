package ie.griffith.tilttaxi

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Disposable
import kotlin.math.roundToInt
import com.badlogic.gdx.Input

internal class DrivingHud(
    private val useTilt: Boolean,
    private val flipPedals: Boolean
) : Disposable{
    private class Button(val label: String, val start: Float){
        val bounds = Rectangle()
        var pressed = false
    }

    private val left = Button("Left", 0.35f)
    private val right = Button("Right", 0.52f)
    private val brake = Button("Brake",if(flipPedals) 0.84f else 0.03f)
    private val gas = Button("Accelerate", if(flipPedals) 0.03f else 0.84f)
    private val buttons = listOf(left, right, brake, gas)
    private val pedals = listOf(brake, gas)
    private val retry = Rectangle()
    private val batch = SpriteBatch()
    private val font = BitmapFont()

    val tiltActive: Boolean
        get() = useTilt && Gdx.input.isPeripheralAvailable(Input.Peripheral.Accelerometer)

    private val visibleButtons: List<Button>
        get() = if(tiltActive) pedals else buttons

    private val pixel = Pixmap(1, 1, Pixmap.Format.RGBA8888).let{

        it.setColor(Color.WHITE)
        it.fill()
        val texture = Texture(it)
        it.dispose()
        texture
    }

    private var width = 0
    private var height = 0

    val accelerating get() = gas.pressed
    val braking get() = brake.pressed
    val steering get() = (if (right.pressed) 1f else 0f) - (if(left.pressed) 1f else 0f)

    fun resize(width: Int, height: Int){
        this.width = width
        this.height = height
        batch.projectionMatrix.setToOrtho2D(0f, 0f, width.toFloat(), height.toFloat())
        font.data.setScale(height / 300f)

        for(button in buttons){
            button.bounds.set(width * button.start, height * 0.04f, width * 0.13f, height * 0.15f)
        }

        retry.set(width * 0.42f, height * 0.32f, width * 0.16f, height * 0.12f)
    }

    fun readInput() {
        buttons.forEach { it.pressed = false }

        for (pointer in 0 until Gdx.input.maxPointers) {
            if (!Gdx.input.isTouched(pointer)) continue

            val x = Gdx.input.getX(pointer).toFloat()
            val y = (height - Gdx.input.getY(pointer)).toFloat()

            visibleButtons.forEach { button ->
                if (button.bounds.contains(x, y)) button.pressed = true
            }
        }
    }
        fun wantsRetry(): Boolean{
            return Gdx.input.justTouched() &&
                retry.contains(Gdx.input.x.toFloat(),(height - Gdx.input.y).toFloat())
        }

        fun draw(speed: Float, score: Int, message: String, gameOver: Boolean){
            batch.begin()

            if(gameOver){
                batch.setColor(0.04f, 0.07f, 0.12f, 0.82f)
                batch.draw(pixel, width * 0.27f, height * 0.26f, width * 0.46f, height * 0.48f)
                batch.setColor(Color.WHITE)

                font.draw(batch, "Game over", 0f, height * 0.65f, width.toFloat(), Align.center, false)
                font.draw(batch, "Final score: $score", 0f, height * 0.56f, width.toFloat(), Align.center, false)
                drawButton("Retry", retry, false)
            }else{
                for(button in visibleButtons){
                    drawButton(button.label, button.bounds, button.pressed)
                }

                batch.setColor(0.04f, 0.08f, 0.12f, 0.85f)
                batch.draw(pixel, width * 0.02f, height * 0.83f, width * 0.54f, height * 0.14f)
                batch.setColor(Color.WHITE)

                val x = width * 0.035f
                font.draw(batch, "Score $score    ${(speed * 3.6f).roundToInt()} km/h", x, height * 0.95f)
                font.draw(batch, message, x, height * 0.89f)
            }

            batch.end()
        }

        private fun drawButton(label: String, b: Rectangle, pressed: Boolean){
            batch.setColor(0.08f, 0.12f, 0.19f, if (pressed) 1f else 0.85f)
            batch.draw(pixel, b.x, b.y, b.width, b.height)
//            batch.setColor(Color.WHITE)
            val alpha = if(pressed) 1f else 0.87f
            when(label){
                "Brake" -> batch.setColor(0.48f, 0.15f, 0.17f, alpha)
                "Accelerate" -> batch.setColor(0.10f, 0.37f, 0.30f, alpha)
                else -> batch.setColor(0.08f, 0.12f, 0.19f, alpha)
            }
            font.draw(
                batch,
                label,
                b.x,
                b.y + (b.height + font.capHeight) / 2f,
                b.width,
                Align.center,
                false
            )
        }

        override fun dispose(){
            batch.dispose()
            font.dispose()
            pixel.dispose()
        }
    }

