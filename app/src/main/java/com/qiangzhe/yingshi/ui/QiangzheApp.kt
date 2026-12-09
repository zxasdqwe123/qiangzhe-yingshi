package com.qiangzhe.yingshi.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.qiangzhe.yingshi.player.PlayerArgs
import com.qiangzhe.yingshi.ui.config.ConfigScreen
import com.qiangzhe.yingshi.ui.detail.DetailScreen
import com.qiangzhe.yingshi.ui.download.DownloadScreen
import com.qiangzhe.yingshi.ui.home.HomeScreen
import com.qiangzhe.yingshi.ui.live.LiveScreen
import com.qiangzhe.yingshi.ui.mine.MineScreen
import com.qiangzhe.yingshi.ui.search.SearchScreen

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabItem(Routes.HOME, "首页", Icons.Rounded.Home),
    TabItem(Routes.LIVE, "直播", Icons.Rounded.LiveTv),
    TabItem(Routes.SEARCH, "搜索", Icons.Rounded.Search),
    TabItem(Routes.MINE, "我的", Icons.Rounded.Person),
)

@Composable
fun QiangzheApp() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = TABS.any { it.route == route }
    val context = LocalContext.current

    fun openDetail(siteKey: String, vodId: String, name: String, pic: String, remarks: String) {
        nav.navigate(Routes.detail(siteKey, vodId, name, pic, remarks))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    TABS.forEach { tab ->
                        val selected = tab.route == route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    nav.navigate(tab.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                indicatorColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenDetail = { vod -> openDetail(vod.siteKey, vod.id, vod.name, vod.pic, vod.remarks) },
                    onOpenConfig = { nav.navigate(Routes.CONFIG) },
                )
            }
            composable(Routes.LIVE) {
                LiveScreen(onPlay = { args, _, _ -> context.startActivity(args.toIntent(context)) })
            }
            composable(Routes.SEARCH) {
                SearchScreen(onOpenDetail = { vod -> openDetail(vod.siteKey, vod.id, vod.name, vod.pic, vod.remarks) })
            }
            composable(Routes.MINE) {
                MineScreen(
                    onOpenDetail = ::openDetail,
                    onResume = { history ->
                        // 记录里没带完整剧集列表，所以先进详情页，由"继续观看"恢复进度
                        openDetail(history.siteKey, history.vodId, history.name, history.pic, history.remarks)
                    },
                    onOpenConfig = { nav.navigate(Routes.CONFIG) },
                    onOpenDownload = { nav.navigate(Routes.DOWNLOAD) },
                )
            }
            composable(Routes.DOWNLOAD) {
                DownloadScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.CONFIG) {
                ConfigScreen(onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.DETAIL,
                arguments = listOf(
                    navArgument("siteKey") { type = NavType.StringType },
                    navArgument("vodId") { type = NavType.StringType },
                    navArgument("name") { type = NavType.StringType; defaultValue = "" },
                    navArgument("pic") { type = NavType.StringType; defaultValue = "" },
                    navArgument("remarks") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { backStackEntry ->
                val args = backStackEntry.arguments
                DetailScreen(
                    siteKey = args?.getString("siteKey").orEmpty(),
                    vodId = args?.getString("vodId").orEmpty(),
                    name = args?.getString("name").orEmpty(),
                    pic = args?.getString("pic").orEmpty(),
                    remarks = args?.getString("remarks").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onPlay = { vod, sourceIndex, episodeIndex, positionMs ->
                        context.startActivity(
                            PlayerArgs.of(vod, sourceIndex, episodeIndex, positionMs).toIntent(context)
                        )
                    },
                )
            }
        }
    }
}
