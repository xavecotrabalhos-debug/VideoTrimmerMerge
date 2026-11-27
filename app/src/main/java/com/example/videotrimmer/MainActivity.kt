package com.example.videotrimmer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileInputStream

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    VideoMergerScreen()
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoMergerScreen() {
    val context = LocalContext.current
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var isProcessing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("Selecione 2 ou mais vídeos para começar.") }

    val pickVideosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedUris = selectedUris + uris
            statusMessage = "${selectedUris.size} vídeo(s) na fila."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Recortar 3s & Juntar",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Extrai os 3 primeiros segundos de cada vídeo e une tudo em um único MP4 na sua Galeria.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    pickVideosLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                enabled = !isProcessing,
                modifier = Modifier.weight(1f)
            ) {
                Text("Adicionar Vídeos")
            }

            if (selectedUris.isNotEmpty()) {
                OutlinedButton(
                    onClick = {
                        selectedUris = emptyList()
                        statusMessage = "Lista limpa."
                    },
                    enabled = !isProcessing
                ) {
                    Text("Limpar")
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(selectedUris) { index, uri ->
                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .padding(12.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${index + 1}. ${getFileName(context, uri)} (0s - 3s)",
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        TextButton(
                            onClick = {
                                selectedUris = selectedUris.toMutableList().apply { removeAt(index) }
                            },
                            enabled = !isProcessing
                        ) {
                            Text("Remover")
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (isProcessing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
        }

        Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                isProcessing = true
                statusMessage = "Processando e unindo vídeos..."
                mergeFirstThreeSeconds(
                    context = context,
                    uris = selectedUris,
                    onSuccess = { savedName ->
                        isProcessing = false
                        statusMessage = "Salvo na Galeria: Movies/$savedName"
                        Toast.makeText(context, "Vídeo salvo com sucesso!", Toast.LENGTH_LONG).show()
                    },
                    onError = { error ->
                        isProcessing = false
                        statusMessage = "Erro: $error"
                    }
                )
            },
            enabled = selectedUris.isNotEmpty() && !isProcessing,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(if (isProcessing) "Processando..." else "Juntar Primeiros 3 Segundos")
        }
    }
}

@OptIn(UnstableApi::class)
private fun mergeFirstThreeSeconds(
    context: Context,
    uris: List<Uri>,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    val outputFile = File(context.cacheDir, "merged_${System.currentTimeMillis()}.mp4")

    val editedItems = uris.map { uri ->
        val clippingConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(0L)
            .setEndPositionMs(3000L) // 3000 ms = 3 segundos
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(clippingConfig)
            .build()

        EditedMediaItem.Builder(mediaItem).build()
    }

    val sequence = EditedMediaItemSequence(editedItems)
    val composition = Composition.Builder(listOf(sequence)).build()

    val transformer = Transformer.Builder(context)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                try {
                    val savedName = saveVideoToGallery(context, outputFile)
                    outputFile.delete()
                    onSuccess(savedName)
                } catch (e: Exception) {
                    onError(e.message ?: "Falha ao salvar na galeria")
                }
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                outputFile.delete()
                onError(exportException.localizedMessage ?: "Erro desconhecido na exportação")
            }
        })
        .build()

    transformer.start(composition, outputFile.absolutePath)
}

private fun saveVideoToGallery(context: Context, sourceFile: File): String {
    val fileName = "Clip3s_${System.currentTimeMillis()}.mp4"
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES)
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
    }

    val resolver = context.contentResolver
    val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }

    val itemUri = resolver.insert(collection, values)
        ?: throw IllegalStateException("Não foi possível criar arquivo no MediaStore")

    resolver.openOutputStream(itemUri)?.use { outputStream ->
        FileInputStream(sourceFile).use { inputStream ->
            inputStream.copyTo(outputStream)
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        values.clear()
        values.put(MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(itemUri, values, null, null)
    }

    return fileName
}

private fun getFileName(context: Context, uri: Uri): String {
    var name = "Vídeo"
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (cursor.moveToFirst() && nameIndex >= 0) {
            name = cursor.getString(nameIndex)
        }
    }
    return name
}
