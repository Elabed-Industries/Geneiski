package app.eddy.browser.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Https
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.eddy.browser.R
import app.eddy.browser.data.database.SiteSettings
import app.eddy.browser.data.models.CookieMode
import app.eddy.browser.data.models.ProtectionLevel
import app.eddy.browser.privacy.SiteFeature
import app.eddy.browser.settings.SettingsPage
import app.eddy.browser.ui.theme.Dimens
import app.eddy.browser.ui.theme.LocalStudioColors
import app.eddy.browser.ui.theme.MonoFontFamily
import app.eddy.browser.ui.theme.StudioCard
import app.eddy.browser.ui.theme.TintedIconTile
import app.eddy.browser.util.UrlUtils
import app.eddy.browser.util.plural
import app.eddy.browser.util.str

/**
 * Built-in Ad Blocking & Privacy Protection Control Center with 1-tap toggle switches,
 * live blocked-request telemetry, protection presets, and optional per-site override.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyShieldSheet(
    vm: BrowserViewModel,
    tab: BrowserTab?,
    onDismiss: () -> Unit,
) {
    val studio = LocalStudioColors.current
    val settings by vm.settingsState.collectAsStateWithLifecycle()
    val rules by vm.blockerRules.collectAsStateWithLifecycle()
    val level = ProtectionLevel.of(settings)
    val webPage = tab != null && UrlUtils.isWebUrl(tab.url)
    val host = if (webPage && tab != null) UrlUtils.displayHost(tab.url) else ""
    var siteRefresh by remember { mutableIntStateOf(0) }
    val siteSettings = remember(host, tab?.incognito, siteRefresh) {
        if (host.isNotBlank() && tab != null) vm.sites.peek(host, tab.incognito) else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = studio.elevatedCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Dimens.gutter)
                .padding(bottom = 20.dp)
                .testTag("privacy_shield_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header + Live Blocked Telemetry
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val activeShield = settings.adBlock || settings.trackerProtection
                TintedIconTile(
                    icon = Icons.Rounded.Shield,
                    tint = if (activeShield) studio.aiPurple else MaterialTheme.colorScheme.error,
                    size = 44.dp,
                    iconSize = 22.dp,
                    cornerRadius = 14.dp,
                    filled = true,
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = str(R.string.privacy_shield_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (activeShield) {
                            str(R.string.privacy_shield_active_summary, rules)
                        } else {
                            str(R.string.privacy_shield_paused_summary)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Telemetry Counters Row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShieldMetricPill(
                    label = str(R.string.privacy_shield_blocked_label),
                    value = "%,d".format(vm.blocker.blockedTotal.get()),
                    modifier = Modifier.weight(1f),
                )
                ShieldMetricPill(
                    label = str(R.string.privacy_shield_stripped_label),
                    value = "%,d".format(vm.blocker.strippedTotal.get()),
                    modifier = Modifier.weight(1f),
                )
                ShieldMetricPill(
                    label = str(R.string.privacy_shield_rules_label),
                    value = "%,d".format(rules),
                    modifier = Modifier.weight(1f),
                )
            }

            // Protection Level Presets
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProtectionLevel.entries.forEach { preset ->
                    val enabled = preset != ProtectionLevel.CUSTOM || level == ProtectionLevel.CUSTOM
                    FilterChip(
                        selected = level == preset,
                        enabled = enabled,
                        onClick = {
                            if (preset != ProtectionLevel.CUSTOM) {
                                vm.launchSettings { preset.applyTo(it) }
                            }
                        },
                        label = {
                            Text(
                                when (preset) {
                                    ProtectionLevel.BALANCED -> str(R.string.level_balanced)
                                    ProtectionLevel.STRICT -> str(R.string.level_strict)
                                    ProtectionLevel.CUSTOM -> str(R.string.level_custom)
                                },
                            )
                        },
                        modifier = Modifier.testTag("shield_preset_${preset.name.lowercase()}"),
                    )
                }
            }

            // Per-site toggle if browsing a web page
            if (webPage && tab != null && host.isNotBlank()) {
                StudioCard(
                    containerColor = studio.obsidianBackground,
                    borderColor = studio.aiPurpleBorder,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ShieldToggleRow(
                        icon = Icons.Rounded.Language,
                        title = str(R.string.privacy_shield_site_toggle, host),
                        subtitle = plural(R.plurals.blocked_on_this_page, tab.blockedCount),
                        checked = siteSettings?.contentBlocking != SiteSettings.BLOCK,
                        enabled = settings.adBlock || settings.trackerProtection,
                        tag = "shield_switch_site",
                        onToggle = { allow ->
                            vm.setSiteSetting(tab, SiteFeature.CONTENT_BLOCKING, if (allow) null else SiteSettings.BLOCK)
                            siteRefresh++
                        },
                    )
                }
            }

            // Core Ad Blocking & Privacy Protection Switches
            StudioCard(
                containerColor = studio.obsidianBackground,
                borderColor = studio.hairlineBorder,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    ShieldToggleRow(
                        icon = Icons.Rounded.Shield,
                        title = str(R.string.ad_blocking),
                        subtitle = str(R.string.blocks_requests_to_known_ad_servers_doma, rules),
                        checked = settings.adBlock,
                        tag = "shield_switch_ad_block",
                        onToggle = { on -> vm.launchSettings { it.copy(adBlock = on) } },
                    )
                    HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    ShieldToggleRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = str(R.string.tracker_protection),
                        subtitle = str(R.string.blocks_analytics_and_tracking_domains),
                        checked = settings.trackerProtection,
                        tag = "shield_switch_tracker_protection",
                        onToggle = { on -> vm.launchSettings { it.copy(trackerProtection = on) } },
                    )
                    HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    ShieldToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = str(R.string.do_not_track_and_global_privacy_control),
                        subtitle = str(R.string.asks_sites_not_to_sell_or_share_your_dat),
                        checked = settings.doNotTrack,
                        tag = "shield_switch_dnt_gpc",
                        onToggle = { on -> vm.launchSettings { it.copy(doNotTrack = on) } },
                    )
                    HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    ShieldToggleRow(
                        icon = Icons.Rounded.Https,
                        title = str(R.string.https_only_mode),
                        subtitle = str(R.string.loads_sites_over_https_and_warns_before),
                        checked = settings.httpsOnly,
                        tag = "shield_switch_https_only",
                        onToggle = { on -> vm.launchSettings { it.copy(httpsOnly = on) } },
                    )
                    HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    ShieldToggleRow(
                        icon = Icons.Rounded.Cookie,
                        title = str(R.string.privacy_shield_block_3p_cookies),
                        subtitle = if (settings.cookieMode == CookieMode.BLOCK_ALL) {
                            str(R.string.block_all_may_break_sites)
                        } else {
                            str(R.string.block_third_party)
                        },
                        checked = settings.cookieMode != CookieMode.ALLOW_ALL,
                        tag = "shield_switch_cookies",
                        onToggle = { on ->
                            vm.launchSettings {
                                it.copy(cookieMode = if (on) CookieMode.BLOCK_THIRD_PARTY else CookieMode.ALLOW_ALL)
                            }
                        },
                    )
                    HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    ShieldToggleRow(
                        icon = Icons.Rounded.Security,
                        title = str(R.string.show_blocking_badge),
                        subtitle = str(R.string.privacy_shield_badge_summary),
                        checked = settings.showBlockingBadge,
                        tag = "shield_switch_badge",
                        onToggle = { on -> vm.launchSettings { it.copy(showBlockingBadge = on) } },
                    )
                    HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    ShieldToggleRow(
                        icon = Icons.Rounded.VisibilityOff,
                        title = str(R.string.always_open_incognito),
                        subtitle = str(R.string.new_tabs_links_from_other_apps_and_widge),
                        checked = settings.alwaysIncognito,
                        tag = "shield_switch_incognito",
                        onToggle = { on -> vm.launchSettings { it.copy(alwaysIncognito = on) } },
                    )
                    HorizontalDivider(color = studio.hairlineBorder, modifier = Modifier.padding(horizontal = 14.dp))
                    ShieldToggleRow(
                        icon = Icons.Rounded.Science,
                        title = str(R.string.biotech_scientific_focus_mode),
                        subtitle = str(R.string.biotech_scientific_focus_mode_summary),
                        checked = settings.scientificFocusMode,
                        tag = "shield_switch_scientific_focus",
                        onToggle = { on -> vm.launchSettings { it.copy(scientificFocusMode = on) } },
                    )
                }
            }

            // Quick Actions: Filter Lists & Full Privacy Settings
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        vm.settingsStack.clear()
                        vm.settingsStack.add(SettingsPage.PRIVACY)
                        vm.settingsStack.add(SettingsPage.FILTER_LISTS)
                        vm.screen = Screen.SETTINGS
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("shield_open_filter_lists"),
                ) {
                    Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.filter_lists), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        vm.settingsStack.clear()
                        vm.settingsStack.add(SettingsPage.PRIVACY)
                        vm.screen = Screen.SETTINGS
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("shield_open_full_privacy"),
                ) {
                    Icon(Icons.Rounded.Security, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(str(R.string.privacy_shield_all_settings), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ShieldMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val studio = LocalStudioColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = studio.obsidianBackground,
        border = BorderStroke(1.dp, studio.hairlineBorder),
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = studio.aiPurple,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShieldToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    enabled: Boolean = true,
    onToggle: (Boolean) -> Unit,
) {
    val studio = LocalStudioColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch) { onToggle(it) }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked && enabled) studio.aiPurple else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )
    }
}
