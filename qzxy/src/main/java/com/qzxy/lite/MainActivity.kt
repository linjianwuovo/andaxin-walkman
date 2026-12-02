package com.qzxy.lite

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.qzxy.lite.data.session.Session
import com.qzxy.lite.ui.bath.BathScreen
import com.qzxy.lite.ui.bill.BillDetailScreen
import com.qzxy.lite.ui.campus.CampusScreen
import com.qzxy.lite.ui.mine.MineScreen
import com.qzxy.lite.ui.login.LoginScreen
import com.qzxy.lite.ui.scan.ScanScreen
import com.qzxy.lite.ui.theme.QzxyTheme
import com.qzxy.lite.ui.wallet.WalletScreen
import com.qzxy.lite.ui.style.*

@Composable
fun QzxyFeature(onExit: () -> Unit, darkTheme: Boolean, uiStyle: QzxyUiStyle, modifier: Modifier = Modifier) {
    QzxyTheme(darkTheme = darkTheme) {
        QzxyStyleTheme(style = uiStyle, dark = darkTheme) {
            QzxyNavHost(onExit = onExit, modifier = modifier)
        }
    }
}

@Composable
private fun QzxyNavHost(onExit: () -> Unit, modifier: Modifier) {
    val container = LocalContext.current.appContainer
    val session: Session? by container.sessionStore.session.collectAsState()
    val navController = rememberNavController()
    // 首次组合时决定起点：已有会话直接进设备列表，否则进登录页（登录后 id 自动获取）。
    val startDestination = remember { if (session?.isLoggedIn == true) Routes.CAMPUS else Routes.LOGIN }
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

    /**
     * 统一返回：栈里有上一页就回退，否则回首页。
     * 直接 popBackStack() 在栈只剩一页（如从通知/恢复态直接进入 bath）时会返回 false，
     * 表现为按钮点了没反应，用户再按系统返回键就直接退出到桌面。
     */
    fun goBack() {
        if (!navController.popBackStack()) {
            navController.navigate(Routes.CAMPUS) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    // 会话失效（logout/clear）时回到登录页。
    LaunchedEffect(session?.isLoggedIn) {
        if (session?.isLoggedIn != true &&
            navController.currentDestination?.route != Routes.LOGIN
        ) {
            navController.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
        }
    }

    val atFeatureRoot = currentRoute != null && navController.previousBackStackEntry == null
    BackHandler(enabled = atFeatureRoot, onBack = onExit)

    QzScaffold(
        modifier = modifier,
        topBar = {
            if (atFeatureRoot) {
                QzCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().statusBarsPadding()) {
                        QzButton(onClick = onExit) { Text("返回 AndaXin") }
                    }
                }
            }
        },
        bottomBar = {
            if (currentRoute in Routes.TAB_ROUTES) {
                QzBottomBar(
                    tabs = listOf(
                        QzTab(Routes.CAMPUS, Icons.Filled.Home, "首页"),
                        QzTab(Routes.WALLET, Icons.Filled.AccountBalanceWallet, "钱包"),
                        QzTab(Routes.MINE, Icons.Filled.Person, "我的"),
                    ),
                    selected = currentRoute.orEmpty(),
                    onSelected = { route ->
                        navController.navigate(route) {
                            popUpTo(Routes.CAMPUS) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.LOGIN) {
                LoginScreen(
                    onLoginSuccess = {
                        navController.navigate(Routes.CAMPUS) { popUpTo(0) { inclusive = true } }
                    },
                )
            }

            composable(Routes.CAMPUS) {
                CampusScreen(
                    onOpenBath = { sn, deviceSn, name, type ->
                        val route = "bath?sn=${android.net.Uri.encode(sn)}" +
                            "&deviceSn=${android.net.Uri.encode(deviceSn)}" +
                            "&name=${android.net.Uri.encode(name)}" +
                            "&type=${android.net.Uri.encode(type)}"
                        // launchSingleTop：同一台设备重复点击只保留一个 bath 页面，
                        // 否则每点一次就压入一层，"完成·返回"看起来像在同一个"已完成"页面里循环。
                        navController.navigate(route) { launchSingleTop = true }
                    },
                    onOpenScan = { navController.navigate(Routes.SCAN) { launchSingleTop = true } },
                )
            }

            composable(Routes.SCAN) {
                ScanScreen(
                    onBack = { goBack() },
                    onUseDevice = { snCode, deviceSncode, displayName ->
                        // 扫描识别出的设备同样走网络下单；snCode/deviceSncode 取自 device/info/mac，
                        // 不能用本地归一化 MAC（会被服务端判 306 设备不在线）。
                        val route = "bath?sn=${android.net.Uri.encode(snCode)}" +
                            "&deviceSn=${android.net.Uri.encode(deviceSncode)}" +
                            "&name=${android.net.Uri.encode(displayName)}" +
                            "&type=NET"
                        navController.navigate(route) { launchSingleTop = true }
                    },
                )
            }

            composable(Routes.MINE) {
                MineScreen(
                    onOpenBillDetail = { navController.navigate(Routes.BILL_DETAIL) },
                    onLogout = {
                        // 本地清会话即可触发 LaunchedEffect 跳转；服务端 logout 由仓库尽力而为。
                        container.sessionStore.clear()
                    },
                )
            }

            composable(Routes.BILL_DETAIL) {
                BillDetailScreen(onBack = { goBack() })
            }

            composable(
                route = "bath?sn={sn}&deviceSn={deviceSn}&name={name}&type={type}",
                arguments = listOf(
                    navArgument("sn") { type = NavType.StringType; defaultValue = "" },
                    navArgument("deviceSn") { type = NavType.StringType; defaultValue = "" },
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                    navArgument("type") { type = NavType.StringType; defaultValue = "NET" },
                ),
            ) { entry ->
                BathScreen(
                    sn = entry.arguments?.getString("sn").orEmpty(),
                    deviceSn = entry.arguments?.getString("deviceSn").orEmpty(),
                    deviceName = entry.arguments?.getString("name").orEmpty(),
                    deviceType = entry.arguments?.getString("type").orEmpty(),
                    onBack = { goBack() },
                )
            }

            composable(Routes.WALLET) {
                WalletScreen(onBack = { goBack() })
            }
        }
    }
}

private object Routes {
    const val LOGIN = "login"
    const val CAMPUS = "campus"
    const val SCAN = "scan"
    const val MINE = "mine"
    const val BILL_DETAIL = "billDetail"
    const val WALLET = "wallet"

    /** 底部菜单栏覆盖的三个主页面。 */
    val TAB_ROUTES = setOf(CAMPUS, WALLET, MINE)
}
