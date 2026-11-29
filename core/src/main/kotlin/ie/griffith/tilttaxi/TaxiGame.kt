package ie.griffith.tilttaxi

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.math.Intersector
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.math.collision.BoundingBox
import com.badlogic.gdx.utils.ScreenUtils
import net.mgsx.gltf.loaders.glb.GLBLoader
import net.mgsx.gltf.scene3d.attributes.PBRColorAttribute
import net.mgsx.gltf.scene3d.scene.SceneAsset
import net.mgsx.gltf.scene3d.shaders.PBRShaderProvider
import kotlin.math.abs
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.g2d.Animation
import com.badlogic.gdx.graphics.g3d.particles.values.MeshSpawnShapeValue.Triangle.pick

private const val LOOP_LENGTH = 160f
private const val PICKUP_Z = -40f
private const val DROPOFF_Z = -100f
private const val MAX_SPEED = 40f
private const val CRAWL_SPEED = 2.5f
private const val SCORE_SPEED = 9f
private const val CAR_SCALE = 1.15f

fun interface RunResultListener{
    fun onRunFinished(score: Int, pickedUp: Int, droppedOff: Int, satisfaction: Int)
}

class TaxiGame(
    private val busyTraffic: Boolean,
    private val useTilt: Boolean,
    private val sensitivity: Int,
    private val flipPedals: Boolean,
    private val nightCity: Boolean,
    private val resultListener: RunResultListener
) : ApplicationAdapter() {
    private class StreetPiece(
        val instance: ModelInstance,
        val x: Float,
        val y: Float,
        val z: Float
    )

    private class TrafficCar(
        val instance: ModelInstance,
        val x: Float,
        val startZ: Float,
        val velocity: Float,
        val bounds: BoundingBox
    ) {
        var z = startZ
    }

    private val assets = mutableListOf<SceneAsset>()
    private val street = mutableListOf<StreetPiece>()
    private val sceneryModels = mutableListOf<Model>()
    private val centrePieces = mutableListOf<ModelInstance>()
    private val traffic = mutableListOf<TrafficCar>()
    private val hitArea = Rectangle()

    private lateinit var ground: Model
    private lateinit var groundInstance: ModelInstance
    private lateinit var taxi: ModelInstance
    private lateinit var taxiBounds: BoundingBox
    private lateinit var batch: ModelBatch
    private lateinit var camera: PerspectiveCamera
    private lateinit var lighting: Environment
    private lateinit var hud: DrivingHud

    private var taxiX = 7.2f
    private var speed = CRAWL_SPEED
    private var travelled = 0f
    private var score = 0f
    private var bayTime = 0f
    private var deliveredFares = 0
    private var pickedUp = 0
    private var passengerSeconds = 0f
    private var satisfactionTotal = 0
    private var tiltNeutral: Float? = null
    private var filteredTilt = 0f
    private var passengerOnboard = false
    private var gameOver = false

    override fun create() {
        batch = ModelBatch(PBRShaderProvider.createDefault(0))
        hud = DrivingHud(useTilt, flipPedals)
        camera = PerspectiveCamera(
            58f,
            Gdx.graphics.width.toFloat(),
            Gdx.graphics.height.toFloat()
        )
        camera.near = 0.1f
        camera.far = 130f

        lighting = Environment().apply {
            if(nightCity){
                set(ColorAttribute(ColorAttribute.AmbientLight, 0.27f, 0.30f, 0.43f, 1f))
                add(DirectionalLight().set(0.32f, 0.40f, 0.62f, -1f, -1.5f, -0.5f))
            } else{
                set(ColorAttribute(ColorAttribute.AmbientLight, 0.6f, 0.6f, 0.65f, 1f))
                add(DirectionalLight().set(0.9f, 0.85f, 0.75f, -1f, -1.5f, -0.5f))
            }
        }

        buildStreet()

        taxi = ModelInstance(load("models/vehicles/taxi.glb"))
        taxiBounds = taxi.calculateBoundingBox(BoundingBox())
        taxi.transform
            .setToRotation(Vector3.Y, 180f)
            .scale(CAR_SCALE, CAR_SCALE, CAR_SCALE)

        buildTraffic()

        resetRun()
    }

    private fun buildTraffic() {
        val sedan = load("models/vehicles/sedan.glb")
        val suv = load("models/vehicles/suv.glb")
        val lanes = floatArrayOf(-7.2f, -3.2f, 3.2f, 7.2f)
        val carsPerLane = if (busyTraffic) 4 else 2
        val gap = 172f / carsPerLane

        for ((lane, x) in lanes.withIndex()) {
            // The left lanes come toward us. The right lanes drive away.
            val velocity = if (lane < 2) 11f + lane * 2f else -(12f + (lane - 2) * 2f)

            for (slot in 0 until carsPerLane) {
                val model = if ((lane + slot) % 2 == 0) sedan else suv

                // Stagger the cars so all four lanes don't start in one row.
                val z = -12f - lane * 2f - slot * gap
                addTraffic(model, x, z, velocity)
            }
        }
    }

    private fun buildStreet() {
        val attributes =
            (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
        val grass = Material(PBRColorAttribute.createBaseColorFactor(Color.valueOf("82936E")))
        ground = ModelBuilder().createBox(280f, 0.2f, 210f, grass, attributes)
        groundInstance = ModelInstance(ground)
        groundInstance.transform.setToTranslation(0f, -0.23f, -65f)

        val road = load("models/roads/road-straight.glb")
        val entry = load("models/roads/road-side-entry.glb")
        val bay = load("models/roads/road-side.glb")
        val exit = load("models/roads/road-side-exit.glb")

        // Two tiles across give us two lanes in each direction.
        for (tile in -1..14) {
            val z = -tile * 10f
            val rightTile = when (tile) {
                3, 9 -> entry
                4, 10 -> bay
                5, 11 -> exit
                else -> road
            }

            place(road, -5.2f, -0.1f, z, 90f, 10f)
            place(rightTile, 5.2f, -0.1f, z, -90f, 10f)
        }

        val buildingA = load("models/buildings/building-a.glb")
        val buildingB = load("models/buildings/building-b.glb")
        val lamp = load("models/roads/light-square.glb")
        val sign = load("models/roads/road-sign-street.glb")
        val parasol = load("models/buildings/detail-parasol-a.glb")

        // placing the buildings
        place(buildingA, -25f, -0.13f, -22f, 90f, 6f)
        place(buildingB, 26f, -0.13f, -68f, -90f, 5f)
        place(buildingB, -27f, -0.13f, -106f, 90f, 5f)
        place(buildingA, 25f, -0.13f, -116f, -90f, 6f)

        for (z in listOf(-20f, -50f, -80f, -110f, -135f)) {
            place(lamp, -11.5f, -0.13f, z, -90f, 7f)
            place(lamp, 14.2f, -0.13f, z, 90f, 7f)
        }

        // putting the sign and umbrellas beside the pickup area.
        place(sign, 13.8f, -0.13f, PICKUP_Z, 90f, 7f)
        place(parasol, 19f, -0.13f, -40f, 0f, 7f)
        place(parasol, 21f, -0.13f, -47f, 0f, 7f)
        place(sign, 13.8f, -0.13f, DROPOFF_Z, 90f, 7f)
        addRoadsideScenery(attributes)
    }
    private fun addRoadsideScenery(attributes: Long) {
        val builder = ModelBuilder()

        fun paint(hex: String) =
            Material(PBRColorAttribute.createBaseColorFactor(Color.valueOf(hex)))

        fun addCentre(model: Model, y: Float) {
            sceneryModels.add(model)
            val instance = ModelInstance(model)
            instance.transform.setToTranslation(0f, y, -65f)
            centrePieces.add(instance)
        }

        addCentre(builder.createBox(2.42f, 0.02f, 180f, paint("55595C"), attributes), 0.092f)
        addCentre(builder.createBox(0.10f, 0.008f, 180f, paint("E9D688"), attributes), 0.108f)

        val trunk = builder.createCylinder(0.35f, 2f, 0.35f, 6, paint("76553A"), attributes)
        val crown = builder.createCone(3.4f, 4.4f, 3.4f, 7, paint("496D40"), attributes)
        val pickupPost = builder.createBox(0.3f, 1.8f, 0.3f, paint("FFB532"), attributes)
        val dropoffPost = builder.createBox(0.3f, 1.8f, 0.3f, paint("42C976"), attributes)
        sceneryModels.addAll(listOf(trunk, crown, pickupPost, dropoffPost))

        // Scatter trees with gaps so the street still feels open.
        for ((index, z) in listOf(-12f, -25f, -58f, -76f, -113f, -132f).withIndex()) {
            val x = 17f + (index % 3) * 2f
            place(trunk, -x, 0.87f, z, 0f, 1f)
            place(crown, -x, 3.5f, z, 0f, 1f)
            place(trunk, x, 0.87f, z - 4f, 0f, 0.85f)
            place(crown, x, 3.0f, z - 4f, 0f, 0.85f)
        }

        //
        place(pickupPost, 13.3f, 0.8f, PICKUP_Z, 0f, 1f)
        place(dropoffPost, 13.3f, 0.8f, DROPOFF_Z, 0f, 1f)
        fun makeBayStripe(hex: String): Model{
            val color = Color.valueOf(hex)
            val material = paint(hex)

            material.set(
                ColorAttribute.createEmissive(color.r * 0.35f, color.g * 0.35f, color.b * 0.35f, 1f
                )
            )
            return builder.createBox(2.2f, 0.012f, 0.8f, material, attributes)
                .also{sceneryModels.add(it)}
        }

        val yellowStripe = makeBayStripe("FFD21A")
        val greenStripe = makeBayStripe("36E277")

        for(offset in listOf(-3f, 3f)){
            place(yellowStripe,10.9f, 0.022f, PICKUP_Z + offset, 0f, 1f)
        }

        for(offset in listOf(-3f, 0f, 3f)){
            place(greenStripe, 10.9f, 0.022f, DROPOFF_Z + offset, 0f, 1f)
        }
    }

    private fun load(path: String): Model {
        val asset = GLBLoader().load(Gdx.files.internal(path))
        assets.add(asset)
        return asset.scene.model
    }

    private fun place(model: Model, x: Float, y: Float, z: Float, yaw: Float, scale: Float) {
        val instance = ModelInstance(model)
        instance.transform.setToRotation(Vector3.Y, yaw).scale(scale, scale, scale)
        street.add(StreetPiece(instance, x, y, z))
    }

    private fun addTraffic(model: Model, x: Float, z: Float, velocity: Float) {
        val instance = ModelInstance(model)
        val bounds = instance.calculateBoundingBox(BoundingBox())
        val yaw = if (velocity < 0f) 180f else 0f
        instance.transform.setToRotation(Vector3.Y, yaw).scale(CAR_SCALE, CAR_SCALE, CAR_SCALE)
        traffic.add(TrafficCar(instance, x, z, velocity, bounds))
    }

    private fun streetZ(startZ: Float): Float {
        val z = startZ + travelled

//        return if(z > 10f) z - LOOP_LENGTH else z
        return if (z > 20f) z - LOOP_LENGTH else z
    }

    private fun resetRun() {
        taxiX = 7.2f
        speed = CRAWL_SPEED
        travelled = 0f
        score = 0f
        bayTime = 0f
        deliveredFares = 0
        pickedUp = 0
        passengerSeconds = 0f
        satisfactionTotal =0
        tiltNeutral = null
        filteredTilt = 0f
        passengerOnboard = false
        gameOver = false

        for (car in traffic) {
            car.z = car.startZ
            car.instance.transform.setTranslation(car.x, 0f, car.z)
        }

        moveView()
    }

    private fun moveView() {
        for (piece in street) {
            piece.instance.transform.setTranslation(piece.x, piece.y, streetZ(piece.z))
        }

        taxi.transform.setTranslation(taxiX, 0f, 0f)
        camera.position.set(taxiX * 0.65f, 7.8f, 10.5f)
        camera.up.set(Vector3.Y)
        camera.lookAt(1.5f, 0.25f, -18f)
        camera.update()
    }

    private fun updateRun(dt: Float) {
        hud.readInput()
        val previousX = taxiX
        val acceleration = when {
            hud.braking -> -19f
            hud.accelerating -> 10f
            else -> -3f
        }

        // Release the gas or brake to slow down to a crawl.
        speed = (speed + acceleration * dt).coerceIn(CRAWL_SPEED, MAX_SPEED)
        val distance = speed * dt
        travelled = (travelled + distance) % LOOP_LENGTH

        val pickupZ = streetZ(PICKUP_Z)
        val dropoffZ = streetZ(DROPOFF_Z)
        val nearestBay = minOf(abs(pickupZ), abs(dropoffZ))
        val room = ((15f - nearestBay) / 10f).coerceIn(0f, 1f) * 3.1f
        val steering = if (hud.tiltActive) readTilt(dt) else hud.steering

        // Let the taxi cross into the oncoming lanes and enter either bay.
        taxiX = (taxiX + steering * speed * 0.45f * dt)
            .coerceIn(-8.2f, 8.2f + room)

        updateTraffic(dt, previousX)
        moveView()
        if (gameOver) return

        if (speed >= SCORE_SPEED) score += distance
        updateFare(dt, if (passengerOnboard) dropoffZ else pickupZ)
    }

    private fun updateFare(dt: Float, targetZ: Float){
        if(passengerOnboard) passengerSeconds += dt

        val inBay = taxiX >= 10.1f && abs(targetZ) <= 4.5f

        bayTime = if(inBay && speed <= 3.5f) bayTime + dt else 0f
        if(bayTime<1.5f) return

        if(passengerOnboard){
            val lateSeconds = (passengerSeconds -15f).coerceAtLeast(0f)
            val rating = (100 - (lateSeconds * 4f).toInt()).coerceAtLeast(0)
            satisfactionTotal += rating
            deliveredFares++
        }else{
            pickedUp++
            passengerSeconds = 0f
        }

        passengerOnboard = !passengerOnboard
        bayTime = 0f
    }

    private fun readTilt(dt: Float): Float {
        val input = Gdx.input
        val x = input.accelerometerX
        val y = input.accelerometerY
        val z = input.accelerometerZ

        // Wait for the first real reading before saving the neutral angle.
        if (abs(x) + abs(y) + abs(z) < 1f) return 0f

        val landscapeDevice = input.nativeOrientation == Input.Orientation.Landscape
        val nativeX = if (landscapeDevice) -y else x
        val nativeY = if (landscapeDevice) x else y

        // Read the axis that points across the screen in this orientation.
        val sideways = when (input.rotation) {
            90 -> -nativeY
            180 -> nativeX
            270 -> nativeY
            else -> -nativeX
        }
        val neutral = tiltNeutral ?: sideways.also { tiltNeutral = it }
        val gain = when (sensitivity) {
            0 -> 0.20f
            2 -> 0.45f
            else -> 0.30f
        }

        // Ignore small movements and ease into bigger turns.
        val amount = ((neutral - sideways) * gain).coerceIn(-1f, 1f)
        val target = if (abs(amount) < 0.08f) 0f else amount
        filteredTilt += (target - filteredTilt) * (dt * 10f).coerceAtMost(1f)
        return filteredTilt
    }



    private fun updateTraffic(dt: Float, previousX: Float) {
        for (car in traffic) {
            val oldZ = car.z
            val newZ = oldZ + (car.velocity + speed) * dt
            val halfWidth = (taxiBounds.width + car.bounds.width) * CAR_SCALE * 0.48f
            val halfLength = (taxiBounds.depth + car.bounds.depth) * CAR_SCALE * 0.48f

            hitArea.set(car.x - halfWidth, -halfLength, halfWidth * 2f, halfLength * 2f)

            if (Intersector.intersectSegmentRectangle(previousX, -oldZ, taxiX, -newZ, hitArea)) {
                gameOver = true
            }

            car.z = when {
                newZ > 22f -> -150f
                newZ < -150f -> 22f
                else -> newZ
            }

            car.instance.transform.setTranslation(car.x, 0f, car.z)
        }
    }

    override fun resize(width: Int, height: Int) {
        camera.viewportWidth = width.toFloat()
        camera.viewportHeight = height.toFloat()
        camera.update()
        hud.resize(width, height)
    }

    override fun render() {
        if(!gameOver){
            updateRun(Gdx.graphics.deltaTime.coerceAtMost(0.05f))

            if(gameOver){
                val satisfaction = if (deliveredFares == 0) -1 else satisfactionTotal / deliveredFares
                resultListener.onRunFinished(score.toInt(), pickedUp, deliveredFares, satisfaction)
            }
        }

//        ScreenUtils.clear(0.62f, 0.78f, 0.92f, 1f, true)
        if(nightCity){
            ScreenUtils.clear(0.05f, 0.09f, 0.19f, 1f, true)
        }else{
            ScreenUtils.clear(0.62f, 0.78f, 0.92f, 1f, true)
        }
        batch.begin(camera)
        batch.render(groundInstance, lighting)
        for (piece in centrePieces) batch.render(piece, lighting)
        for (piece in street) batch.render(piece.instance, lighting)
        for (car in traffic) batch.render(car.instance, lighting)
        batch.render(taxi, lighting)
        batch.end()

        val targetZ = streetZ(if(passengerOnboard) DROPOFF_Z else PICKUP_Z)
        val distance = if(targetZ <= 0f) -targetZ else LOOP_LENGTH - targetZ
        val task = if(passengerOnboard) "Drop-off: green bay" else "Pickup: Yellow bay"
        val message = when{
            bayTime > 0f && passengerOnboard -> "Passenger getting out..."
            bayTime > 0f -> "Passenger getting in..."
            abs(targetZ) <= 4.5f -> "$task - slow down"
            else -> "$task in ${distance.toInt()} m"
        }
        hud.draw(speed, score.toInt(), "$message | Fares $deliveredFares", gameOver)
    }

    override fun dispose() {
        hud.dispose()
        batch.dispose()
        ground.dispose()
        assets.forEach { it.dispose() }
        sceneryModels.forEach { it.dispose() }
    }
}
