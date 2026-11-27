package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.SelectableGeminiModels
import com.example.localization.StudioPreferences
import com.example.localization.StudioStrings
import com.example.localization.SupportedLanguages
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateCarbon

@Composable
fun SettingsDialog(
    preferences: StudioPreferences,
    strings: StudioStrings,
    isLocalOnlyMode: Boolean = false,
    onSaveApiKey: (String) -> Unit = {},
    onSelectModel: (String) -> Unit,
    onToggleHighThinking: (Boolean) -> Unit,
    onToggleSearchGrounding: (Boolean) -> Unit,
    onToggleMapsGrounding: (Boolean) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var apiKeyDraft by remember(preferences.customGeminiApiKey) {
        mutableStateOf(preferences.customGeminiApiKey)
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, GlassBorder, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = SlateCarbon
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.settings,
                        style = MaterialTheme.typography.titleLarge,
                        color = EmeraldGlow
                    )
                    TextButton(onClick = onDismiss) {
                        Text(strings.close)
                    }
                }

                if (isLocalOnlyMode) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = strings.geminiApiKeyLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = ElectricCyan
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.geminiApiKeyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        placeholder = { Text("AIza...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldGlow,
                            unfocusedBorderColor = GlassBorder
                        )
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { onSaveApiKey(apiKeyDraft) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("save_api_key_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGlow,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Text(strings.saveKeyAction, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = GlassBorder)
                }

                Spacer(Modifier.height(12.dp))
                Text(strings.modelLabel, style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                Spacer(Modifier.height(8.dp))

                SelectableGeminiModels.forEach { model ->
                    val selected = preferences.selectedModel == model.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .border(
                                1.dp,
                                if (selected) EmeraldGlow else GlassBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .background(ElevatedGlass, RoundedCornerShape(12.dp))
                            .clickable { onSelectModel(model.id) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = { onSelectModel(model.id) })
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(model.label, style = MaterialTheme.typography.labelLarge)
                                Text(model.tierBadge, style = MaterialTheme.typography.labelSmall, color = EmeraldGlow)
                            }
                            Text(
                                text = model.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = GlassBorder)
                Spacer(Modifier.height(12.dp))

                SettingToggleRow(
                    title = strings.highThinkingLabel,
                    subtitle = strings.highThinkingDesc,
                    checked = preferences.highThinkingEnabled,
                    onCheckedChange = onToggleHighThinking
                )
                SettingToggleRow(
                    title = strings.searchGroundingLabel,
                    subtitle = "Gemini 3.8 Flash • googleSearch",
                    checked = preferences.searchGroundingEnabled,
                    onCheckedChange = onToggleSearchGrounding
                )
                SettingToggleRow(
                    title = strings.mapsGroundingLabel,
                    subtitle = "Gemini 3.8 Flash • googleMaps",
                    checked = preferences.mapsGroundingEnabled,
                    onCheckedChange = onToggleMapsGrounding
                )

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = GlassBorder)
                Spacer(Modifier.height(12.dp))

                Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                Spacer(Modifier.height(8.dp))

                SupportedLanguages.forEach { lang ->
                    val selected = preferences.languageCode == lang.code
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLanguage(lang.code) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = { onSelectLanguage(lang.code) })
                        Spacer(Modifier.width(8.dp))
                        Text(lang.displayName, style = MaterialTheme.typography.bodyLarge)
                    }
                }

                if (!isLocalOnlyMode) {
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CoralCrimson.copy(alpha = 0.18f),
                            contentColor = CoralCrimson
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.signOut)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
