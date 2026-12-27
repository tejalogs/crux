package org.crux.ui.screen.status

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import org.crux.ui.component.BottomSheetSceneStrategy
import org.crux.ui.component.SheetDismissGuard
import org.crux.ui.route.Route
import org.crux.ui.screen.status.action.PostFromArticleSheet
import org.crux.ui.screen.status.action.SmartReplyBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
internal fun EntryProviderScope<NavKey>.statusEntryBuilder(
    navigate: (Route) -> Unit,
    onBack: () -> Unit,
) {
    // Shared by the sheet (swipe down, tap beside it) and its content, which asks before work is lost.
    val postDismissGuard = SheetDismissGuard()
    entry<Route.Status.PostFromArticle>(
        metadata =
            BottomSheetSceneStrategy.bottomSheet(
                expandFully = true,
                dismissGuard = postDismissGuard,
            ),
    ) { args ->
        PostFromArticleSheet(
            requestKey = args.key,
            title = args.title,
            url = args.url,
            navigate = navigate,
            onBack = onBack,
            dismissGuard = postDismissGuard,
        )
    }

    entry<Route.Status.SmartReply>(
        metadata =
            BottomSheetSceneStrategy.bottomSheet(
                expandFully = true,
            ),
    ) { args ->
        SmartReplyBottomSheet(
            statusKey = args.statusKey,
            accountType = args.accountType,
            initialText = args.initialText,
            authorName = args.authorName,
            authorHandle = args.authorHandle,
            mediaDescription = args.mediaDescription,
            parentContext = args.parentContext,
            navigate = navigate,
            onBack = onBack,
        )
    }
}
