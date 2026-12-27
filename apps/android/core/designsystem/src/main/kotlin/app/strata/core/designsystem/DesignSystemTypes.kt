package app.strata.core.designsystem

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Home
import androidx.compose.ui.graphics.vector.ImageVector

enum class AuthVisualState {
    IDLE,
    SUBMITTING,
    ENTERING
}

enum class StrataNavTab(val route: String, val icon: ImageVector) {
    OVERVIEW("overview", Icons.Rounded.Home),
    OPERATIONS("operations", Icons.AutoMirrored.Rounded.ReceiptLong),
    CAPITAL("capital", Icons.Rounded.AccountBalanceWallet),
    PLANS("plans", Icons.Rounded.EventRepeat)
}

enum class OtpCodeStatus {
    IDLE,
    VERIFYING,
    ERROR,
    SUCCESS
}
