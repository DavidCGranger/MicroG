/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package com.mgoogle.android.gms.auth;

/**
 * The token service under the name the first versions of Google's client library look for: they
 * make both the package and the class of it from the account type ("com.mgoogle" here).
 */
public class GetToken extends com.google.android.gms.auth.GetToken {
}
