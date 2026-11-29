// Copyright (C) 2026  Henrique Almeida <me@h3nc4.com>
// Copyright (C) 2026  Vijayyaso
// Modified (C) 2026  Sujan (YANavGesture) — 2026-11-29
//
// This file is part of YANavGesture, a modified version of NavGesture and HyperGesture.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <https://www.gnu.org/licenses/>.

package com.vijayyaso.navgesture.ui

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.vijayyaso.navgesture.R

@Composable
internal fun AboutScreen(model: AppModel, onOpenCredits: () -> Unit) {
    val context = LocalContext.current
    val sourceUrl = stringResource(R.string.url_source)
    val licenseUrl = stringResource(R.string.url_license)
    SettingsGroup {
        InfoRow(
            title = stringResource(R.string.app_name),
            supporting = stringResource(R.string.about_description),
        )
        ValueRow(
            stringResource(R.string.about_version),
            model.diagnostics.appVersionName ?: stringResource(R.string.diag_unknown),
        )
        // A device with no browser throws ActivityNotFoundException, which startFirst absorbs.
        NavigationRow(
            title = stringResource(R.string.about_source),
            supporting = stringResource(R.string.value_source),
        ) { context.startFirst(Intent(Intent.ACTION_VIEW, sourceUrl.toUri())) }
        NavigationRow(
            title = stringResource(R.string.diag_license),
            supporting = stringResource(R.string.value_license),
        ) { context.startFirst(Intent(Intent.ACTION_VIEW, licenseUrl.toUri())) }
        InfoRow(
            title = stringResource(R.string.about_license_notice_title),
            supporting = stringResource(R.string.about_license_notice_body),
        )
    }
    HelpGroup()
    SettingsGroup(title = stringResource(R.string.section_credits)) {
        NavigationRow(
            title = stringResource(R.string.section_credits),
            supporting = stringResource(R.string.credits_summary),
            tag = TestTags.ROW_CREDITS,
            onClick = onOpenCredits,
        )
        // github build only: Play forbids links to outside payment. Supports NavGesture's creator.
        Store.SupportRow()
    }
}

/** The upstream projects and contributors YANavGesture is built on. */
@Composable
internal fun CreditsScreen() {
    val context = LocalContext.current
    val navGestureUrl = stringResource(R.string.url_navgesture)
    val hyperGestureUrl = stringResource(R.string.url_hypergesture)
    SettingsGroup(title = stringResource(R.string.credits_section_upstream)) {
        NavigationRow(
            title = stringResource(R.string.credit_navgesture),
            supporting = stringResource(R.string.credit_navgesture_body),
            tag = TestTags.ROW_CREDIT_NAVGESTURE,
        ) { context.startFirst(Intent(Intent.ACTION_VIEW, navGestureUrl.toUri())) }
        NavigationRow(
            title = stringResource(R.string.credit_hypergesture),
            supporting = stringResource(R.string.credit_hypergesture_body),
            tag = TestTags.ROW_CREDIT_HYPERGESTURE,
        ) { context.startFirst(Intent(Intent.ACTION_VIEW, hyperGestureUrl.toUri())) }
    }
    SettingsGroup(title = stringResource(R.string.credits_section_contributors)) {
        InfoRow(
            title = stringResource(R.string.credit_victor),
            supporting = stringResource(R.string.credit_victor_body),
        )
        InfoRow(
            title = stringResource(R.string.credit_cts),
            supporting = stringResource(R.string.credit_cts_body),
        )
        InfoRow(
            title = stringResource(R.string.credit_fluid),
            supporting = stringResource(R.string.credit_fluid_body),
        )
        InfoRow(
            title = stringResource(R.string.credit_ubikitouch),
            supporting = stringResource(R.string.credit_ubikitouch_body),
        )
    }
}

/** Ways to report issues or suggest changes for YANavGesture. */
@Composable
private fun HelpGroup() {
    val context = LocalContext.current
    val bugUrl = stringResource(R.string.url_report_bug)
    val featureUrl = stringResource(R.string.url_request_feature)
    SettingsGroup(title = stringResource(R.string.section_help_feedback)) {
        NavigationRow(
            title = stringResource(R.string.about_report_bug),
            supporting = stringResource(R.string.about_report_bug_body),
            tag = TestTags.ROW_REPORT_BUG,
        ) { context.startFirst(Intent(Intent.ACTION_VIEW, bugUrl.toUri())) }
        NavigationRow(
            title = stringResource(R.string.about_request_feature),
            supporting = stringResource(R.string.about_request_feature_body),
            tag = TestTags.ROW_REQUEST_FEATURE,
        ) { context.startFirst(Intent(Intent.ACTION_VIEW, featureUrl.toUri())) }
    }
}
