package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ConversionRegistry
import com.example.core.FileCategory
import com.example.documentengine.CodeSnippetGenerator
import com.example.ui.theme.Blue500
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFormatShiftColors
import kotlinx.coroutines.delay

private enum class SnippetLanguage(val label: String, val activeColor: Color) {
    PYTHON("Python", Blue500),
    NODE("Node.js", Emerald600),
    HTML("HTML5 / JS", Color(0xFFEA580C)),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeSnippetSheet(
    initialCategory: FileCategory = FileCategory.IMAGE,
    initialSource: String = "png",
    initialTarget: String = "jpg",
    onDismiss: () -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    var selCategory by remember { mutableStateOf(initialCategory) }
    var selSource by remember { mutableStateOf(initialSource) }
    var selTarget by remember { mutableStateOf(initialTarget) }
    var activeLang by remember { mutableStateOf(SnippetLanguage.PYTHON) }
    var copied by remember { mutableStateOf(false) }

    val sourceOptions = ConversionRegistry.REGISTRY[selCategory]?.sourceFormats.orEmpty()
    val targetOptions = ConversionRegistry.getContractTargetsForSource(selCategory, selSource)
        .ifEmpty { ConversionRegistry.getAvailableTargets(selCategory) }

    val bundle = remember(selCategory, selSource, selTarget) {
        CodeSnippetGenerator.generate(selCategory, selSource, selTarget)
    }

    val currentCode = when (activeLang) {
        SnippetLanguage.PYTHON -> bundle.python
        SnippetLanguage.NODE -> bundle.node
        SnippetLanguage.HTML -> bundle.html
    }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (extra.isDark) Color(0xFF0F172A) else Color.White,
        contentColor = extra.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Emerald500.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = null, tint = Emerald400)
                    }
                    Column {
                        Text("Developer API & Code Snippets", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Local ${selSource.uppercase()} → ${selTarget.uppercase()} recipes",
                            style = MaterialTheme.typography.labelMedium,
                            color = extra.textMuted
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close),
                        tint = extra.textMuted
                    )
                }
            }

            // Parameter Selectors
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SnippetDropdown(
                    label = "Category",
                    value = selCategory.displayLabel,
                    options = FileCategory.entries.map { it.id to it.displayLabel },
                    modifier = Modifier.weight(1f),
                    onSelect = { id ->
                        val cat = FileCategory.fromId(id) ?: FileCategory.IMAGE
                        selCategory = cat
                        val srcs = ConversionRegistry.REGISTRY[cat]?.sourceFormats.orEmpty()
                        val newSrc = srcs.firstOrNull() ?: "png"
                        selSource = newSrc
                        selTarget = ConversionRegistry.getContractTargetsForSource(cat, newSrc).firstOrNull() ?: "jpg"
                    }
                )
                SnippetDropdown(
                    label = "Source",
                    value = selSource.uppercase(),
                    options = sourceOptions.map { it to it.uppercase() },
                    modifier = Modifier.weight(1f),
                    onSelect = { src ->
                        selSource = src
                        val validTargets = ConversionRegistry.getContractTargetsForSource(selCategory, src)
                        if (selTarget !in validTargets && validTargets.isNotEmpty()) {
                            selTarget = validTargets.first()
                        }
                    }
                )
                SnippetDropdown(
                    label = "Target",
                    value = selTarget.uppercase(),
                    options = targetOptions.map { it to it.uppercase() },
                    modifier = Modifier.weight(1f),
                    onSelect = { tgt -> selTarget = tgt }
                )
            }

            // Language Tabs + Copy
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SnippetLanguage.entries.forEach { lang ->
                        val selected = activeLang == lang
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) lang.activeColor else extra.glassInputBg)
                                .border(
                                    1.dp,
                                    if (selected) lang.activeColor else extra.glassCardBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { activeLang = lang }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("snippet_tab_${lang.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lang.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else extra.textSecondary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(extra.glassInputBg)
                        .border(1.dp, extra.glassCardBorder, RoundedCornerShape(10.dp))
                        .clickable {
                            clipboard.setText(AnnotatedString(currentCode))
                            copied = true
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("copy_snippet_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = if (copied) Emerald400 else extra.textPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (copied) "Copied!" else "Copy",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (copied) Emerald400 else extra.textPrimary
                    )
                }
            }

            HorizontalDivider(color = extra.glassCardBorder)

            // Monospace Code Block
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(extra.codeTerminalBg)
                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(14.dp))
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = currentCode,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = extra.codeTerminalText,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun SnippetDropdown(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    val extra = LocalFormatShiftColors.current
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label.uppercase(),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = extra.textMuted,
            letterSpacing = 0.6.sp
        )
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(extra.glassInputBg)
                    .border(1.dp, extra.glassCardBorder, RoundedCornerShape(10.dp))
                    .clickable { expanded = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = extra.textPrimary)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = extra.textMuted, modifier = Modifier.size(16.dp))
            }

            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (id, display) ->
                    DropdownMenuItem(
                        text = { Text(display, fontSize = 12.sp) },
                        onClick = {
                            expanded = false
                            onSelect(id)
                        }
                    )
                }
            }
        }
    }
}
