package com.starseeker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import android.location.Geocoder
import com.google.android.gms.location.LocationServices
import java.util.Locale
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.Anchor
import com.google.ar.core.Plane
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.UnavailableException
import com.starseeker.data.PlayerRepository
import com.starseeker.data.PlayerState
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var player: PlayerState
    private lateinit var cameraPreview: PreviewView
    private lateinit var zoneLabel: TextView
    private lateinit var envLabel: TextView
    private lateinit var sampsonMarker: ImageView
    private lateinit var evidenceSlate: TextView
    private lateinit var dialogueContainer: LinearLayout
    private lateinit var dialogueText: TextView
    private lateinit var statusContainer: LinearLayout
    private lateinit var statusText: TextView

    private lateinit var cameraExecutor: ExecutorService
    private var arSession: Session? = null
    private var planeCount = 0
    private var sampsonAnchor: Anchor? = null
    private val CAMERA_PERMISSION = 100

    private val sampsonLines = listOf(
        "Starseeker. You're late, but you're here. Name's Sampson. Chief Sampson to you until you earn otherwise.\n\nThis is your first field assignment. Try not to make it your last.",
        "Victim was a research scientist. Worked out of this lab. Found dead roughly six hours ago. Body's already been pulled. Official cause is still open. What isn't open is the list of things that should still be in this room and aren't.",
        "Personal data slate—damaged, mostly wiped.\nContainment vial for an active sample—gone.\nExternal sensor logs from the time of death—redacted down to nothing useful.\nAnd a research token that accessed his secondary files. Also missing.\n\nSomeone cleaned up. Or he hid things before they got to him. Either way, your job is to find what's left and tell me what it means.",
        "You work for the Office of the Galactic Governance. Remember that. You file a report with me when you're done. How you get there is your business. Walk the zone, talk to people, pick up what you find. Just don't disappear on me.",
        "Your sensor layer is already active. You'll see it when you examine something. Most people won't. Don't advertise it.\n\nAnything you pick up goes into your inventory. Examine it there. You can keep it, turn it in, or get rid of it. What you choose gets noted. We keep records on how new Starseekers handle sensitive material. Consider that your first lesson.",
        "This lab's been swept. You're not going to find the missing pieces standing here. Exterior's the next place to look. After that, talk to whoever's still willing to talk. Some of them won't want the official version written down. That's their problem. And maybe yours.",
        "When you have enough, or when you decide you don't, come back and file. I'll be here.\n\nOr don't. Free movement isn't a privilege I'm granting you. It's just how the job works until someone decides it doesn't.",
        "Lab's yours. Don't touch anything that's still marked. And Starseeker—if you find something that doesn't add up, you bring it to me before you bring it to anyone else.\n\nUnderstood?"
    )
    private var lineIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        player = PlayerRepository.load(this)
        cameraExecutor = Executors.newSingleThreadExecutor()

        cameraPreview = findViewById(R.id.camera_preview)
        zoneLabel = findViewById(R.id.zone_label)
        envLabel = findViewById(R.id.env_label)
        sampsonMarker = findViewById(R.id.sampson_marker)
        evidenceSlate = findViewById(R.id.evidence_slate)
        dialogueContainer = findViewById(R.id.dialogue_container)
        dialogueText = findViewById(R.id.dialogue_text)
        statusContainer = findViewById(R.id.status_container)
        statusText = findViewById(R.id.status_text)

        zoneLabel.text = "Lab Zone — Reality View"
        applyNoirLabStyle()
        if (player.storyFlags.evidenceSlateFound) {
            evidenceSlate.visibility = View.GONE
        }
        requestPermissionsAndStart()

        sampsonMarker.setOnClickListener {
            if (!player.storyFlags.talkedToSampson) {
                showDialogue()
            }
        }

        evidenceSlate.setOnClickListener {
            if (!player.storyFlags.evidenceSlateFound) {
                player.storyFlags.evidenceSlateFound = true
                if (!player.inventory.contains("data_slate_fragment")) {
                    player.inventory.add("data_slate_fragment")
                }
                PlayerRepository.save(this, player)
                evidenceSlate.text = "Data Slate Fragment\n(collected)"
                evidenceSlate.setBackgroundColor(0xCC1A3A1A.toInt())
                showStatus()
            }
        }

        dialogueContainer.setOnClickListener { advanceDialogue() }
    }

    private fun applyNoirLabStyle() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val matrix = ColorMatrix().apply {
                setSaturation(0.15f)
                val cool = ColorMatrix(floatArrayOf(
                    0.7f, 0.1f, 0.1f, 0f, -20f,
                    0.1f, 0.8f, 0.2f, 0f, -10f,
                    0.1f, 0.2f, 1.1f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                ))
                postConcat(cool)
            }
            val effect = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
            cameraPreview.setRenderEffect(effect)
        }
        envLabel.text = "Reality View active — lab overlay"
    }

    private fun requestPermissionsAndStart() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.CAMERA)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), CAMERA_PERMISSION)
        } else {
            checkArCoreAndStart()
            fetchLocation()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            checkArCoreAndStart()
            fetchLocation()
        } else {
            envLabel.text = "Camera/location needed for zone mapping"
        }
    }

    private fun checkArCoreAndStart() {
        when (ArCoreApk.getInstance().requestInstall(this, true)) {
            ArCoreApk.InstallStatus.INSTALLED -> startArSession()
            ArCoreApk.InstallStatus.INSTALL_REQUESTED -> envLabel.text = "ARCore install requested"
            else -> {
                envLabel.text = "ARCore unavailable — falling back to camera"
                startCamera()
            }
        }
    }

    private fun startArSession() {
        try {
            arSession = Session(this).apply {
                val config = Config(this).apply {
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                }
                configure(config)
            }
            startCamera()
            startPlaneDetectionLoop()
            envLabel.text = "ARCore active — scanning for planes..."
        } catch (e: UnavailableException) {
            envLabel.text = "ARCore failed: ${e.message}"
            startCamera()
        }
    }

    private fun startPlaneDetectionLoop() {
        val handler = android.os.Handler(mainLooper)
        val runnable = object : Runnable {
            override fun run() {
                arSession?.let { session ->
                    try {
                        val frame = session.update()
                        if (frame.camera.trackingState == TrackingState.TRACKING) {
                            val planes = session.getAllTrackables(Plane::class.java)
                            val trackingPlanes = planes.count { it.trackingState == TrackingState.TRACKING }
                            if (trackingPlanes != planeCount) {
                                planeCount = trackingPlanes
                                envLabel.text = "Planes detected: $planeCount • ${player.locationContext.environmentType}"
                            }

                            if (sampsonAnchor == null && !player.storyFlags.talkedToSampson && trackingPlanes > 0) {
                                val plane = planes.firstOrNull { it.trackingState == TrackingState.TRACKING && it.type == Plane.Type.HORIZONTAL_UPWARD_FACING }
                                plane?.let {
                                    val pose = it.centerPose
                                    sampsonAnchor = it.createAnchor(pose)
                                    sampsonMarker.visibility = View.VISIBLE
                                }
                            }

                            sampsonAnchor?.let { anchor ->
                                if (anchor.trackingState == TrackingState.TRACKING) {
                                    val pose = anchor.pose
                                    val viewMatrix = FloatArray(16)
                                    val projMatrix = FloatArray(16)
                                    frame.camera.getViewMatrix(viewMatrix, 0)
                                    frame.camera.getProjectionMatrix(projMatrix, 0, 0.1f, 100f)
                                    val worldPoint = floatArrayOf(pose.tx(), pose.ty(), pose.tz(), 1f)
                                    val screen = projectToScreen(worldPoint, viewMatrix, projMatrix, cameraPreview.width, cameraPreview.height)
                                    if (screen != null) {
                                        sampsonMarker.x = screen[0] - sampsonMarker.width / 2f
                                        sampsonMarker.y = screen[1] - sampsonMarker.height / 2f
                                        sampsonMarker.visibility = View.VISIBLE
                                    }
                                }
                            }

                            if (planeCount > 0 && !player.storyFlags.evidenceSlateFound) {
                                evidenceSlate.visibility = View.VISIBLE
                            }
                        }
                    } catch (_: Exception) {}
                }
                handler.postDelayed(this, 100)
            }
        }
        handler.post(runnable)
    }

    private fun projectToScreen(world: FloatArray, view: FloatArray, proj: FloatArray, width: Int, height: Int): FloatArray? {
        val clip = FloatArray(4)
        val eye = FloatArray(4)
        android.opengl.Matrix.multiplyMV(eye, 0, view, 0, world, 0)
        android.opengl.Matrix.multiplyMV(clip, 0, proj, 0, eye, 0)
        if (clip[3] == 0f) return null
        val ndcX = clip[0] / clip[3]
        val ndcY = clip[1] / clip[3]
        if (ndcX < -1 || ndcX > 1 || ndcY < -1 || ndcY > 1) return null
        val x = (ndcX + 1) * 0.5f * width
        val y = (1 - ndcY) * 0.5f * height
        return floatArrayOf(x, y)
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(cameraPreview.surfaceProvider)
            }
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview)
            } catch (e: Exception) {
                envLabel.text = "Camera failed: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun fetchLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val client = LocationServices.getFusedLocationProviderClient(this)
        client.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                player.locationContext.realLat = location.latitude
                player.locationContext.realLon = location.longitude
                classifyEnvironment(location.latitude, location.longitude)
            } else {
                envLabel.text = "Location unavailable — using default lab placement"
                player.locationContext.environmentType = "suburban"
                sampsonMarker.visibility = View.VISIBLE
                PlayerRepository.save(this, player)
            }
        }
    }

    private fun classifyEnvironment(lat: Double, lon: Double) {
        val geocoder = Geocoder(this, Locale.getDefault())
        try {
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val address = addresses?.firstOrNull()
            val type = when {
                address == null -> "suburban"
                !address.thoroughfare.isNullOrBlank() && !address.subThoroughfare.isNullOrBlank() -> "urban"
                !address.locality.isNullOrBlank() && address.thoroughfare.isNullOrBlank() -> "rural"
                !address.subLocality.isNullOrBlank() -> "suburban"
                else -> "suburban"
            }
            player.locationContext.environmentType = type
            envLabel.text = "Surroundings mapped • $type • private buildings excluded"
        } catch (e: Exception) {
            player.locationContext.environmentType = "suburban"
            envLabel.text = "Mapped (geocode limited) • suburban • private buildings excluded"
        }
        sampsonMarker.visibility = View.VISIBLE
        PlayerRepository.save(this, player)
    }

    private fun showDialogue() {
        dialogueContainer.visibility = View.VISIBLE
        lineIndex = 0
        dialogueText.text = sampsonLines[0]
    }

    private fun advanceDialogue() {
        lineIndex++
        if (lineIndex < sampsonLines.size) {
            dialogueText.text = sampsonLines[lineIndex]
        } else {
            player.storyFlags.talkedToSampson = true
            PlayerRepository.save(this, player)
            dialogueContainer.visibility = View.GONE
            sampsonMarker.visibility = View.GONE
            sampsonAnchor?.detach()
            sampsonAnchor = null
            showStatus()
        }
    }

    private fun showStatus() {
        statusContainer.visibility = View.VISIBLE
        statusText.text = "Briefing complete. Lab zone active.\nAlignment: ${player.alignment}\nSlate found: ${player.storyFlags.evidenceSlateFound}\nInventory: ${player.inventory.size} items"
    }

    override fun onPause() {
        super.onPause()
        PlayerRepository.save(this, player)
    }

    override fun onDestroy() {
        super.onDestroy()
        arSession?.close()
        cameraExecutor.shutdown()
    }
}
