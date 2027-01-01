package com.atomind.chat.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.atomind.chat.R
import com.atomind.chat.data.model.Protocol
import com.atomind.chat.data.model.EffortMapping
import com.atomind.chat.data.model.Efforts
import com.atomind.chat.data.model.InputModality
import com.atomind.chat.data.model.ModelInfo
import com.atomind.chat.data.model.ProviderConfig
import com.atomind.chat.data.model.ProviderModel
import com.atomind.chat.ui.theme.LocalAtomindPalette
import com.atomind.chat.ui.theme.AtomindDimens
import com.atomind.chat.vm.AppUiState
import com.atomind.chat.vm.AppViewModel

/**
 * Add / edit one provider. Deliberately explicit instead of a wizard: every field the protocols
 * actually use is visible, and the advanced block exposes escape hatches (models path, extra
 * headers, extra body JSON, output ceiling).
 */
@Composable
fun ProviderEditScreen(
    vm: AppViewModel,
    state: AppUiState,
    config: ProviderConfig,
    isNew: Boolean
) {
    var name by remember(config.id) { mutableStateOf(config.name) }
    var baseUrl by remember(config.id) { mutableStateOf(config.baseUrl) }
    var apiKey by remember(config.id) { mutableStateOf(config.apiKey) }
    var protocol by remember(config.id) { mutableStateOf(config.protocol) }
    var modelsPath by remember(config.id) { mutableStateOf(config.modelsPath.orEmpty()) }
    // Each row gets a stable local key so editing a request name, expanding/collapsing or
    // deleting a row never moves another row's state around.
    val drafts = remember(config.id) {
        val initial = config.customModels.ifEmpty {
            config.manualModels.map { ProviderModel(it, it) }
        }
        mutableStateListOf<ModelDraft>().apply {
            var key = 0L
            initial.forEach { add(ModelDraft(key++, it)) }
        }
    }
    var nextDraftKey by remember(config.id) { mutableStateOf(drafts.size.toLong()) }
    var expandedKeys by remember(config.id) { mutableStateOf<Set<Long>>(emptySet()) }
    var retryStrategy by remember(config.id) { mutableStateOf(config.retryStrategy) }
    var fetchingModels by remember { mutableStateOf(false) }
    var fetchedCatalog by remember { mutableStateOf<List<ModelInfo>?>(null) }
    val scope = rememberCoroutineScope()
    val preset = remember(config.presetId) {
        com.atomind.chat.data.provider.ProviderRegistry.preset(config.presetId)
    }
    var headersText by remember(config.id) { mutableStateOf(encodeHeaders(config)) }
    var extraBody by remember(config.id) { mutableStateOf(config.extraBodyJson) }
    var advanced by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var headersError by remember { mutableStateOf(false) }
    var savedOnce by remember { mutableStateOf(false) }

    LaunchedEffect(config.id, isNew) {
        if (!isNew && state.modelsByProvider[config.id].isNullOrEmpty()) {
            vm.refreshModels(config.id, silent = true)
        }
    }

    fun buildConfig(): ProviderConfig {
        val headers = decodeHeaders(headersText)
        return config.copy(
            name = name.trim(),
            baseUrl = baseUrl.trim(),
            apiKey = apiKey.trim(),
            protocol = protocol,
            modelsPath = modelsPath.trim().ifBlank { null },
            manualModels = emptyList(),
            customModels = drafts
                .map { it.model }
                .map { m ->
                    m.copy(
                        id = m.id.trim(),
                        displayName = m.displayName.trim(),
                        effortLevels = m.effortLevels
                            .map { e -> EffortMapping(e.id.trim(), e.apiValue.trim().ifBlank { e.id.trim() }) }
                            .filter { it.id.isNotBlank() }
                    )
                }
                .filter { it.id.isNotBlank() }
                .distinctBy { it.id },
            retryStrategy = retryStrategy,
            extraHeaders = headers,
            extraBodyJson = extraBody.trim()
        )
    }

    AtomindPage(
        title = stringResource(if (isNew) R.string.provider_new_title else R.string.provider_edit_title),
        onBack = { vm.back() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AtomindDimens.gutter)
                .padding(top = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            /* ------------------------------------------------------------ connection */

            SettingsSectionLabel(stringResource(R.string.provider_preset))
            if (preset?.docsUrl?.isNotBlank() == true) {
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                androidx.compose.material3.TextButton(
                    onClick = { uriHandler.openUri(preset.docsUrl) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = stringResource(R.string.provider_get_key_fmt, preset.name),
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalAtomindPalette.current.accent
                    )
                }
            }
            AtomindTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.provider_name)) },
                singleLine = true,
                placeholder = {
                    Text(config.presetId?.let { id -> com.atomind.chat.data.provider.ProviderRegistry.preset(id)?.name }
                        ?: stringResource(R.string.provider_custom))
                }
            )

            Text(
                text = stringResource(R.string.provider_protocol),
                style = MaterialTheme.typography.bodySmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
            )
            val protocols = Protocol.entries
            ChoiceChips(
                options = protocols.map { protocolLabel(it) },
                selectedIndex = protocols.indexOf(protocol),
                onSelect = { protocol = protocols[it] }
            )

            AtomindTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.provider_base_url)) },
                singleLine = true,
                keyboardType = KeyboardType.Uri,
                placeholder = { Text("https://api.example.com/v1") }
            )

            AtomindTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.provider_api_key)) },
                singleLine = true,
                keyboardType = KeyboardType.Text,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                placeholder = preset?.keyHint?.takeIf { it.isNotBlank() }?.let { hint -> { Text(hint) } },
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }, modifier = Modifier.size(AtomindDimens.iconButton)) {
                        Icon(
                            imageVector = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = null
                        )
                    }
                }
            )
            FieldHint(stringResource(R.string.provider_api_key_optional))
            if (preset?.urlPlaceholder == true && preset.baseUrl.contains('<')) {
                FieldHint(stringResource(R.string.providers_preset_placeholder_url_hint))
            }

            Text(
                text = stringResource(R.string.provider_retry_strategy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChoiceChips(
                options = listOf(
                    stringResource(R.string.provider_retry_default),
                    stringResource(R.string.provider_retry_none)
                ),
                selectedIndex = if (retryStrategy == "none") 1 else 0,
                onSelect = { retryStrategy = if (it == 1) "none" else "default" }
            )

            SettingsSectionLabel(stringResource(R.string.provider_model_directory))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecondaryButton(
                    text = if (fetchingModels) {
                        stringResource(R.string.provider_fetching_models)
                    } else {
                        stringResource(R.string.provider_fetch_models)
                    },
                    onClick = {
                        if (fetchingModels) return@SecondaryButton
                        if (baseUrl.isBlank()) {
                            testResult = "Base URL is empty"
                        } else {
                            fetchingModels = true
                            testResult = null
                            scope.launch {
                                val result = vm.fetchRemoteModels(buildConfig())
                                fetchingModels = false
                                result.fold(
                                    onSuccess = { list ->
                                        fetchedCatalog = list
                                        if (list.isEmpty()) {
                                            testResult = "No models returned"
                                        }
                                    },
                                    onFailure = { err ->
                                        testResult = err.message ?: "Failed"
                                    }
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !fetchingModels
                )
                SecondaryButton(
                    text = stringResource(R.string.provider_add_model),
                    onClick = {
                        val key = nextDraftKey
                        nextDraftKey = key + 1
                        drafts.add(
                            ModelDraft(
                                key,
                                ProviderModel(
                                    id = "",
                                    displayName = "",
                                    inputModalities = setOf(InputModality.TEXT, InputModality.IMAGE),
                                    reasoningEnabled = true,
                                    effortLevels = Efforts.defaultMappings()
                                )
                            )
                        )
                        expandedKeys = expandedKeys + key
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            if (drafts.isEmpty()) {
                SettingsCard {
                    SettingsRow(
                        title = stringResource(R.string.provider_model_directory_empty),
                        subtitle = stringResource(R.string.provider_model_directory_hint),
                        onClick = {
                            val key = nextDraftKey
                            nextDraftKey = key + 1
                            drafts.add(
                                ModelDraft(
                                    key,
                                    ProviderModel(
                                        id = "",
                                        displayName = "",
                                        inputModalities = setOf(InputModality.TEXT, InputModality.IMAGE),
                                        reasoningEnabled = true,
                                        effortLevels = Efforts.defaultMappings()
                                    )
                                )
                            )
                            expandedKeys = expandedKeys + key
                        }
                    )
                }
            } else {
                drafts.forEachIndexed { index, draft ->
                    key(draft.key) {
                        if (index > 0) Spacer(Modifier.height(10.dp))
                        ProviderModelCard(
                            model = draft.model,
                            expanded = draft.key in expandedKeys,
                            resolvedHint = state.modelsByProvider[config.id]
                                ?.firstOrNull { it.id == draft.model.id.trim() },
                            onToggleExpand = {
                                expandedKeys = if (draft.key in expandedKeys) {
                                    expandedKeys - draft.key
                                } else {
                                    expandedKeys + draft.key
                                }
                            },
                            onChange = { updated ->
                                val i = drafts.indexOfFirst { it.key == draft.key }
                                if (i >= 0) drafts[i] = draft.copy(model = updated)
                            },
                            onDelete = {
                                drafts.removeAll { it.key == draft.key }
                                expandedKeys = expandedKeys - draft.key
                            }
                        )
                    }
                }
            }

            /* ------------------------------------------------------------ advanced */

            SecondaryButton(
                text = stringResource(R.string.provider_advanced) + if (advanced) "  ▲" else "  ▼",
                onClick = { advanced = !advanced }
            )

            if (advanced) {
                AtomindTextField(
                    value = modelsPath,
                    onValueChange = { modelsPath = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.provider_models_path)) },
                    singleLine = true,
                    placeholder = { Text("/models") }
                )
                if (headersError) {
                    FieldHint(text = "Every line must look like  Header-Name: value", danger = true)
                }
                AtomindTextField(
                    value = headersText,
                    onValueChange = {
                        headersText = it
                        headersError = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.provider_extra_headers)) },
                    singleLine = false,
                    minLines = 2,
                    maxLines = 6,
                    placeholder = { Text("HTTP-Referer: https://example.com") }
                )
                AtomindTextField(
                    value = extraBody,
                    onValueChange = { extraBody = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.provider_extra_body)) },
                    singleLine = false,
                    minLines = 2,
                    maxLines = 8,
                    placeholder = { Text("{\"top_k\": 40}") }
                )
            }

            /* ------------------------------------------------------------ actions */

            Spacer(Modifier.height(4.dp))
            testResult?.let { result ->
                Text(
                    text = result,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result.startsWith("OK")) {
                        com.atomind.chat.ui.theme.LocalAtomindPalette.current.success
                    } else {
                        com.atomind.chat.ui.theme.LocalAtomindPalette.current.danger
                    },
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(
                    text = if (testing) stringResource(R.string.loading) else stringResource(R.string.action_test),
                    onClick = {
                        if (baseUrl.isBlank()) {
                            testResult = "Base URL is empty"
                        } else {
                            testing = true
                            testResult = null
                            vm.testProvider(buildConfig()) { result ->
                                testing = false
                                testResult = result
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !testing
                )
                PrimaryButton(
                    text = stringResource(R.string.action_save),
                    onClick = {
                        if (savedOnce) return@PrimaryButton
                        if (baseUrl.isBlank()) {
                            testResult = "Base URL is empty"
                            return@PrimaryButton
                        }
                        val headers = decodeHeaders(headersText)
                        headersError = headersText.lines().any { line ->
                            val trimmed = line.trim()
                            trimmed.isNotEmpty() && !trimmed.contains(":")
                        }
                        if (headersError) return@PrimaryButton
                        val duplicateId = drafts
                            .map { it.model.id.trim() }
                            .filter { it.isNotBlank() }
                            .groupingBy { it }
                            .eachCount()
                            .entries
                            .firstOrNull { it.value > 1 }
                            ?.key
                        if (duplicateId != null) {
                            testResult = "请求模型名重复：$duplicateId"
                            return@PrimaryButton
                        }
                        savedOnce = true
                        vm.saveProvider(buildConfig().copy(extraHeaders = headers))
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            if (isNew) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.providers_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = com.atomind.chat.ui.theme.LocalAtomindPalette.current.textTertiary
                )
            }
        }
        fetchedCatalog?.let { catalog ->
            ModelPickerDialog(
                availableModels = catalog,
                initialSelectedIds = drafts.map { it.model.id.trim() }.filter { it.isNotBlank() }.toSet(),
                onDismiss = { fetchedCatalog = null },
                onConfirm = { picked ->
                    val existing = drafts.associateBy { it.model.id.trim() }
                    val next = ArrayList<ModelDraft>(picked.size)
                    val nextKeys = HashMap<String, Long>()
                    picked.forEach { info ->
                        val keep = existing[info.id]
                        if (keep != null) {
                            next += keep
                            nextKeys[info.id] = keep.key
                        } else {
                            val key = nextDraftKey
                            nextDraftKey = key + 1
                            next += ModelDraft(
                                key,
                                ProviderModel(
                                    id = info.id,
                                    displayName = info.displayName.ifBlank { info.id },
                                    contextWindow = info.contextWindow,
                                    maxOutputTokens = info.maxOutputTokens,
                                    inputModalities = info.inputs
                                        .filter {
                                            it == InputModality.TEXT ||
                                                it == InputModality.IMAGE ||
                                                it == InputModality.VIDEO ||
                                                it == InputModality.AUDIO
                                        }
                                        .toSet()
                                        .ifEmpty { setOf(InputModality.TEXT) },
                                    reasoningEnabled = true,
                                    effortLevels = Efforts.defaultMappings()
                                )
                            )
                            nextKeys[info.id] = key
                        }
                    }
                    drafts.clear()
                    drafts.addAll(next)
                    // Keep expansion state only for rows that survived the update.
                    val surviving = next.map { it.key }.toSet()
                    expandedKeys = expandedKeys.intersect(surviving)
                    fetchedCatalog = null
                }
            )
        }
    }
}

@Composable
private fun protocolLabel(protocol: Protocol): String = when (protocol) {
    Protocol.OPENAI_CHAT -> stringResource(R.string.protocol_openai_chat)
    Protocol.OPENAI_RESPONSES -> stringResource(R.string.protocol_openai_responses)
    Protocol.ANTHROPIC -> stringResource(R.string.protocol_anthropic)
    Protocol.GEMINI -> stringResource(R.string.protocol_gemini)
}

/** `{"A": "b"}` → `A: b` per line, friendlier to type on a phone keyboard. */
private fun encodeHeaders(config: ProviderConfig): String =
    config.extraHeaders.entries.joinToString("\n") { "${it.key}: ${it.value}" }

private fun decodeHeaders(text: String): Map<String, String> =
    text.lines()
        .mapNotNull { line ->
            val index = line.indexOf(':')
            if (index <= 0) return@mapNotNull null
            val key = line.substring(0, index).trim()
            val value = line.substring(index + 1).trim()
            if (key.isEmpty()) null else key to value
        }
        .toMap()

/** Editor row wrapper: a stable local key plus the model draft it renders. */
private data class ModelDraft(
    val key: Long,
    val model: ProviderModel
)

/**
 * One model on the provider page. The checkbox decides whether it appears in chat; tapping the
 * name makes it the provider's default model (used by new conversations).
 */
@Composable
private fun ModelPickRow(
    model: ModelInfo,
    enabled: Boolean,
    isDefault: Boolean,
    onToggle: () -> Unit,
    onSetDefault: () -> Unit
) {
    val palette = LocalAtomindPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSetDefault)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = model.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) palette.textPrimary else palette.textTertiary
            )
            Text(
                text = model.id,
                style = MaterialTheme.typography.bodySmall,
                color = palette.textTertiary
            )
        }
        if (isDefault) {
            Text(
                text = stringResource(R.string.provider_model_default),
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent
            )
            Spacer(Modifier.width(8.dp))
        }
        Checkbox(
            checked = enabled,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = palette.accent,
                uncheckedColor = palette.textTertiary
            )
        )
    }
}
