package dev.agentx.ui.gallery

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GalleryPhoto(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val bucketName: String,
    val dateModifiedSec: Long
)

private fun requiredGalleryPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

private suspend fun loadDevicePhotos(context: Context, maxItems: Int = 600): List<GalleryPhoto> =
    withContext(Dispatchers.IO) {
        val out = mutableListOf<GalleryPhoto>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                while (cursor.moveToNext() && out.size < maxItems) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    out.add(
                        GalleryPhoto(
                            id = id,
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "Photo",
                            bucketName = cursor.getString(bucketCol) ?: "Other",
                            dateModifiedSec = cursor.getLong(dateCol)
                        )
                    )
                }
            }
        }
        out
    }

/**
 * Lightweight, low-RAM native Kotlin Gallery tool for reading assignment photos/screenshots
 * inside AgentX while Swar Katha plays in the background (Moto G35 4 GB friendly).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    isVisible: Boolean,
    onAttachToChat: (Uri) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val permission = remember { requiredGalleryPermission() }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var photos by remember { mutableStateOf<List<GalleryPhoto>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var selectedAlbum by remember { mutableStateOf<String?>(null) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    fun reload() {
        if (!hasPermission) return
        loading = true
        scope.launch {
            photos = loadDevicePhotos(context)
            loading = false
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) reload()
    }

    LaunchedEffect(isVisible, hasPermission) {
        if (isVisible && hasPermission && photos.isEmpty()) reload()
    }

    BackHandler(enabled = isVisible) {
        if (viewerIndex != null) viewerIndex = null else onClose()
    }

    val albums = remember(photos) {
        photos.map { it.bucketName }.distinct().sorted()
    }
    val filtered = remember(photos, selectedAlbum) {
        if (selectedAlbum == null) photos else photos.filter { it.bucketName == selectedAlbum }
    }

    val activeViewerIdx = viewerIndex
    if (activeViewerIdx != null && filtered.isNotEmpty()) {
        val pagerState = rememberPagerState(
            initialPage = activeViewerIdx.coerceIn(0, filtered.lastIndex),
            pageCount = { filtered.size }
        )
        val currentPhoto = filtered.getOrNull(pagerState.currentPage)
        var showControls by remember { mutableStateOf(true) }
        val photoRotations = remember { androidx.compose.runtime.mutableStateMapOf<Long, Float>() }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val photo = filtered[page]
                var scale by remember(photo.id) { mutableFloatStateOf(1f) }
                var offsetX by remember(photo.id) { mutableFloatStateOf(0f) }
                var offsetY by remember(photo.id) { mutableFloatStateOf(0f) }
                val targetRotation = photoRotations[photo.id] ?: 0f
                val isQuarterTurn = (((targetRotation / 90f).toInt() % 2) + 2) % 2 == 1
                var imgSize by remember(photo.id) { mutableStateOf<Pair<Float, Float>?>(null) }

                LaunchedEffect(targetRotation) {
                    scale = 1f
                    offsetX = 0f
                    offsetY = 0f
                }

                val animatedRotation by animateFloatAsState(
                    targetValue = targetRotation,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                    label = "photo_rotation"
                )

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(photo.id) {
                            detectTapGestures(
                                onTap = { showControls = !showControls },
                                onDoubleTap = {
                                    scale = if (scale > 1.2f) 1f else 2.5f
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            )
                        }
                        .pointerInput(photo.id) {
                            // Only consume pinch (2+ fingers) or pan while zoomed in so HorizontalPager swipes smoothly at 1x!
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pointerCount = event.changes.count { it.pressed }
                                    val isZooming = pointerCount >= 2
                                    val isZoomedIn = scale > 1.02f
                                    if (isZooming || isZoomedIn) {
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                        if (zoom != 1f || (isZoomedIn && (pan.x != 0f || pan.y != 0f))) {
                                            scale = nextScale
                                            if (nextScale > 1.02f) {
                                                offsetX += pan.x
                                                offsetY += pan.y
                                            } else {
                                                offsetX = 0f
                                                offsetY = 0f
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val viewW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val viewH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                    val targetRotScale = remember(isQuarterTurn, imgSize, viewW, viewH) {
                        if (!isQuarterTurn) 1f
                        else {
                            val (iw, ih) = imgSize ?: (viewW to viewH)
                            val safeW = iw.coerceAtLeast(1f)
                            val safeH = ih.coerceAtLeast(1f)
                            val baseFit = minOf(viewW / safeW, viewH / safeH)
                            val dispW = safeW * baseFit
                            val dispH = safeH * baseFit
                            minOf(viewW / dispH.coerceAtLeast(1f), viewH / dispW.coerceAtLeast(1f)).coerceAtMost(3f)
                        }
                    }
                    val animatedRotScale by animateFloatAsState(
                        targetValue = targetRotScale,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                        label = "photo_rot_scale"
                    )
                    val totalScale = scale * animatedRotScale

                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(photo.uri)
                            .size(1600)
                            .crossfade(false)
                            .build(),
                        onSuccess = { state ->
                            val d = state.result.drawable
                            val w = d.intrinsicWidth.toFloat()
                            val h = d.intrinsicHeight.toFloat()
                            if (w > 0f && h > 0f) imgSize = w to h
                        },
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = totalScale,
                                scaleY = totalScale,
                                translationX = offsetX,
                                translationY = offsetY,
                                rotationZ = animatedRotation
                            )
                    )
                }
            }

            // Minimal translucent top bar (toggled on tap)
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewerIndex = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text(
                        text = currentPhoto?.displayName ?: "",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    currentPhoto?.let { photo ->
                        IconButton(onClick = {
                            val cur = photoRotations[photo.id] ?: 0f
                            photoRotations[photo.id] = cur + 90f
                        }) {
                            Icon(Icons.Outlined.RotateRight, contentDescription = "Rotate 90°", tint = Color.White)
                        }
                        IconButton(onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/*"
                                    putExtra(Intent.EXTRA_STREAM, photo.uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share photo"))
                            }
                        }) {
                            Icon(Icons.Outlined.Share, contentDescription = "Share", tint = Color.White)
                        }
                    }
                }
            }

            // Bottom Attach to Chat action (toggled on tap)
            AnimatedVisibility(
                visible = showControls && currentPhoto != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            ) {
                currentPhoto?.let { photo ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.primary,
                        modifier = Modifier.clickable {
                            viewerIndex = null
                            onAttachToChat(photo.uri)
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            Text("Attach to chat", color = colors.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text("Gallery", fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                },
                actions = {
                    if (hasPermission) {
                        IconButton(onClick = { reload() }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!hasPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Outlined.PhotoLibrary, null, tint = colors.primary, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("Allow photo access", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Browse screenshots and assignment photos right inside AgentX.",
                    fontSize = 13.5.sp,
                    color = colors.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permLauncher.launch(permission) }) {
                    Text("Allow photos")
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (albums.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedAlbum == null,
                            onClick = { selectedAlbum = null },
                            label = { Text("All (${photos.size})", fontSize = 12.sp) }
                        )
                        albums.forEach { album ->
                            FilterChip(
                                selected = selectedAlbum == album,
                                onClick = { selectedAlbum = if (selectedAlbum == album) null else album },
                                label = { Text(album, fontSize = 12.sp, maxLines = 1) }
                            )
                        }
                    }
                }

                if (loading && photos.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No photos found.", color = colors.onSurfaceVariant)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 12.dp + dev.agentx.ui.components.LocalBottomSpace.current),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(filtered, key = { _, p -> p.id }) { index, photo ->
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(photo.uri)
                                    .size(320)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = photo.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable { viewerIndex = index }
                            )
                        }
                    }
                }
            }
        }
    }
}
