package com.andaxin.data.capture

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

/**
 * 官方 59 项统一接口里、当前 Beta 还没有专门数据层的那一半。
 *
 * 这里只做协议适配，不缓存、不猜 ID：所有写操作都要界面明确点过才发。
 * URL 和字段来自官方 2.0.5 反编译源码（RemoteDataSource / Constant / 各 Presenter），
 * 字段名一律照官方报文，不按我们的习惯改名。
 */
/** 校方要求上报的客户端版本：始终伪装成官方安小信 2.0.5(79)，与 checkVersion 的 currentVersion 同源。 */
object OfficialClientVersion {
    const val NAME = "2.0.5"
    const val CODE = "79"
}

class OfficialApi(private val school: School) {

    // ── 首页内容 ─────────────────────────────────────────────────────────────

    /** 考勤平台最新活动。 */
data class ActivityBrief(val id: String, val name: String, val reserveState: String)

/** 官方旧课表。 */
data class OfficialTimetable(val week: String, val classWeek: String, val slots: List<OfficialTimetableSlot>)

data class OfficialTimetableSlot(
    val name: String,
    val course: String,
    val teacher: String,
    val startSection: String,
    val endSection: String,
    val time: String,
    val address: String,
)

/** 首页底部服务位。 */
data class BottomService(
    val name: String,
    val jumpUrl: String,
    val typeNo: String,
    val activityNum: String,
    val newFlag: String,
    val picAddress: String,
)

data class Banner(val id: String, val title: String, val imageUrl: String, val target: String, val jumpType: Int)
    data class News(val id: String, val title: String, val summary: String, val source: String, val publishedAt: String, val imageUrl: String, val url: String)
    data class Post(
        val id: String, val type: String, val title: String, val summary: String,
        val author: String, val groupName: String, val publishedAt: String,
        val images: List<String>, val likes: Int, val comments: Int, val liked: Boolean,
    )
    data class Popup(val title: String, val imageUrl: String, val target: String)
    data class HomeContent(
        val banners: List<Banner>, val news: List<News>, val posts: List<Post>, val popup: Popup?,
        val error: String? = null,
    )

    suspend fun homeContent(): Result<HomeContent> = coroutineScope {
        val banners = async { banners() }
        val news = async { newsThree() }
        val posts = async { community(1) }
        val popup = async { activityPopup() }
        val b = banners.await(); val n = news.await(); val p = posts.await(); val w = popup.await()
        val any = b.getOrNull() != null || n.getOrNull() != null || p.getOrNull() != null
        if (!any) return@coroutineScope Result.failure(Exception(b.exceptionOrNull()?.message ?: n.exceptionOrNull()?.message ?: p.exceptionOrNull()?.message ?: "首页内容没拉到"))
        Result.success(HomeContent(
            banners = b.getOrDefault(emptyList()),
            news = n.getOrDefault(emptyList()),
            posts = p.getOrDefault(emptyList()),
            popup = w.getOrNull(),
            error = listOf(b, n, p).firstOrNull { it.isFailure }?.exceptionOrNull()?.message,
        ))
    }

    suspend fun banners(): Result<List<Banner>> = call("$SC/homePage/getBannerList.do") { root ->
        objects(root, "data").map {
            Banner(
                id = it.text("id"), title = it.text("bt", "title"),
                imageUrl = it.text("url", "imgUrl"), target = it.text("tzlj", "sjdfwdz"),
                jumpType = it.optInt("sfysfw", 0),
            )
        }
    }

    suspend fun newsThree(): Result<List<News>> = call("$SC/homePage/getNewsThree.do") { root ->
        objects(root, "data").map { it.toNews() }
    }

    suspend fun community(page: Int = 1): Result<List<Post>> = callGet(
        "$SC/groupPersonal/findCommunityRecommend.do",
        "currentPage" to page.toString(), "pageSize" to "10",
    ) { root -> objects(root, "data").map { it.toPost() } }

    suspend fun activityPopup(): Result<Popup?> = call("$SC/guide/getActivityPopWinList.do") { root ->
        val o = root.optJSONObject("data") ?: return@call null
        val url = o.text("url", "tzlj", "sjdfwdz")
        if (url.isBlank()) null else Popup(o.text("title", "bt"), o.text("imgUrl", "image"), url)
    }

    /** 开屏广告。官方只在启动页消费；当前 Beta 没做启动广告，保留读取能力给以后。 */
    suspend fun advertisement(): Result<JSONObject?> = call("$SC/guide/getAdvertisment.do") { root -> root.optJSONObject("data") }

    // ── 全局搜索 / 帮助 / 服务前置检查 ─────────────────────────────────────

    data class ContactHit(val userCode: String, val userType: String, val name: String, val phone: String, val college: String, val className: String, val title: String)
    data class ServiceHit(val id: String, val name: String, val target: String, val icon: String, val jumpType: Int, val parentFlag: String)
    data class SearchResult(val contacts: List<ContactHit>, val news: List<News>, val services: List<ServiceHit>)
    data class HelpPhone(val phone: String, val raw: JSONObject)
    data class ClickGate(val passed: Boolean, val message: String, val followUpUrl: String)

    suspend fun search(keyword: String): Result<SearchResult> = call(
        "$SC/appService/homeQuery.do", "name" to keyword, "type" to "1",
    ) { root ->
        val d = root.optJSONObject("data") ?: JSONObject()
        SearchResult(
            contacts = arr(d, "contactsVo").map {
                ContactHit(
                    userCode = it.text("XH", "ZGH", "userCode"), userType = it.text("userType"),
                    name = it.text("XM", "name"), phone = it.text("LXFS", "phone"),
                    college = it.text("YX", "college"), className = it.text("BJMC", "className"),
                    title = it.text("DW", "title", "ZW"),
                )
            },
            news = arr(d, "newsVo").map { it.toNews() },
            services = arr(d, "serviceVo").map {
                ServiceHit(
                    id = it.text("id"), name = it.text("mc", "name"),
                    target = it.text("sjdfwdz", "url"), icon = it.text("tpUrl", "tpdz"),
                    jumpType = it.optInt("sfysfw", 0), parentFlag = it.text("parentFlag"),
                )
            },
        )
    }

    /** type: 1 联系人 / 2 服务 / 3 新闻。返回统一的三类结果，界面按需取。 */
    suspend fun searchOne(keyword: String, type: Int): Result<SearchResult> = call(
        "$SC/appService/homeQuery.do", "name" to keyword, "type" to type.toString(),
    ) { root ->
        val d = root.optJSONObject("data") ?: JSONObject()
        SearchResult(
            contacts = arr(d, "contactsVo").map {
                ContactHit(it.text("XH", "ZGH", "userCode"), it.text("userType"), it.text("XM", "name"), it.text("LXFS"), it.text("YX"), it.text("BJMC"), it.text("DW"))
            },
            news = arr(d, "newsVo").map { it.toNews() },
            services = arr(d, "serviceVo").map { ServiceHit(it.text("id"), it.text("mc"), it.text("sjdfwdz"), it.text("tpUrl"), it.optInt("sfysfw", 0), it.text("parentFlag")) },
        )
    }

    /** 社区内容点赞：官方三字段 relationId / relationType / likesPerson。 */
    suspend fun likePost(relationId: String, relationType: String, likesPerson: String): Result<Unit> =
        callUnit("$SC/mainLikes/addMainLikes.do", "relationId" to relationId, "relationType" to relationType, "likesPerson" to likesPerson)

    suspend fun oneKeyHelp(typeCode: String): Result<HelpPhone> = call(
        "$SC/appService/oneKeyHelp.do", "typeCode" to typeCode,
    ) { root -> HelpPhone(root.optString("data"), root) }

    suspend fun whetherClick(clickType: Int): Result<ClickGate> = call(
        "$SC/appService/whetherClick.do", "clickType" to clickType.toString(),
    ) { root ->
        val d = root.optJSONObject("data") ?: JSONObject()
        ClickGate(d.optBoolean("whetherClick", false), root.optString("msg"), d.text("bxUrl", "url"))
    }

    // ── 站内消息（官方旧消息中心）──────────────────────────────────────────

    data class SiteMessage(
        val id: String, val title: String, val content: String, val date: String,
        val read: Boolean, val sysImgType: String, val extend: String,
    )
    data class MessagePage(val items: List<SiteMessage>, val currentPage: Int, val totalPage: Int, val hasNextPage: Boolean)

    suspend fun siteMessages(page: Int = 1, size: Int = 20): Result<MessagePage> = call(
        "$SC/msgCenter/msgList.do", "currentPage" to page.toString(), "pageSize" to size.toString(),
    ) { root ->
        val data = root.optJSONObject("data") ?: JSONObject()
        MessagePage(
            items = arr(data, "data").map {
                SiteMessage(
                    id = it.text("id"), title = it.text("title"), content = it.text("content"),
                    date = it.text("date", "createDate"),
                    read = it.text("readStatus", "readFlag") == "1",
                    sysImgType = it.text("sysImgType"), extend = it.text("extend"),
                )
            },
            currentPage = data.optInt("currentPage", page),
            totalPage = data.optInt("totalPage", 1),
            hasNextPage = data.optBoolean("hasNextPage", false),
        )
    }

    suspend fun readSiteMessage(id: String): Result<Unit> = callUnit("$SC/msgCenter/read.do", "id" to id)

    data class MessageCount(val count: Int, val date: String)
    suspend fun messageCount(): Result<MessageCount> = call("$SC/msgCenter/notReadCount.do", "_userType" to "1") { root ->
        val d = root.optJSONObject("data") ?: JSONObject()
        MessageCount(d.optInt("count", 0), d.optString("date"))
    }

    suspend fun pushCount(): Result<Int> = call("$SC/msgCenter/getNotReadPushCount.do", "_userType" to "1") { root ->
        root.optJSONObject("data")?.optInt("count", 0) ?: 0
    }

    // ── 好友 / 好友分组 ─────────────────────────────────────────────────────

    data class FriendUser(
        val userCode: String, val userType: String, val name: String, val nickname: String,
        val department: String, val avatar: String, val groupId: String, val groupName: String,
        val friendState: String, val newFriend: Boolean,
    )
    data class FriendGroup(val id: String, val name: String)
    data class FriendProfile(
        val userCode: String, val name: String, val nickname: String, val groupId: String, val groupName: String, val avatar: String,
        val phone: String = "", val college: String = "", val gender: String = "", val title: String = "", val email: String = "",
        /** 官方 UserDetailEntity.code：addFriend.do 真正使用的目标编号，可能不同于学号 userCode。 */
        val code: String = "", val userType: String = "",
    )

    suspend fun searchFriends(keyword: String, page: Int = 1): Result<List<FriendUser>> = call(
        "$SC/im/queryNewFriends.do",
        "type" to "3", "friendCode" to keyword, "currentPage" to page.toString(), "pageSize" to "20",
    ) { root -> objects(root, "data").map { it.toFriend() } }

    suspend fun friendRequests(): Result<List<FriendUser>> = call("$SC/im/newFriendList.do") { root ->
        val d = root.optJSONObject("data") ?: return@call emptyList<FriendUser>()
        arr(d, "friendVos").map { it.toFriend() }
    }

    suspend fun newFriendCount(): Result<Int> = call("$SC/im/newFriendCount.do") { root ->
        val d = root.opt("data")
        when (d) { is JSONObject -> d.optInt("count", d.optInt("num", 0)); is Number -> d.toInt(); else -> root.optInt("data", 0) }
    }

    suspend fun friendGroups(): Result<List<FriendGroup>> = call("$SC/im/myGroupList.do") { root ->
        objects(root, "data").map { FriendGroup(it.text("groupId"), it.text("groupName")) }
    }

    suspend fun friends(groupId: String, groupType: String = "1"): Result<List<FriendUser>> = call(
        "$SC/im/friendsList.do", "groupType" to groupType, "groupId" to groupId,
    ) { root -> objects(root, "data").map { it.toFriend() } }

    suspend fun friendProfile(userCode: String): Result<FriendProfile> = call(
        "$SC/im/querySetDetail.do", "userCode" to userCode,
    ) { root -> profileFrom(dataObject(root)) }

    /** 好友/成员资料卡：官方 UserDetailActivity 使用的详情接口，字段比设置页更全。 */
    suspend fun friendDetail(userCode: String, userType: String = ""): Result<FriendProfile> {
        // 官方有两条路径：UserDetailActivity 传当前登录者类型，GroupMemberDetailActivity 传目标成员类型。
        // 服务端对两种类型并不总是同样处理，这里两种都试，拿到带编号/姓名的详情就返回。
        val types = linkedSetOf<String>()
        if (userType.isNotBlank()) types += userType
        val mine = school.userType()
        if (mine.isNotBlank()) types += mine
        if (types.isEmpty()) types += ""
        var last: Throwable? = null
        var fallback: FriendProfile? = null
        for (type in types) {
            val result = call(
                "$SC/im/queryFriendDetail.do", "userCode" to userCode, "userType" to type,
            ) { root -> profileFrom(dataObject(root)) }
            val profile = result.getOrNull()
            if (profile != null && (profile.code.isNotBlank() || profile.userCode.isNotBlank() || profile.name.isNotBlank())) {
                return Result.success(profile)
            }
            if (profile != null && fallback == null) fallback = profile
            if (result.isFailure) last = result.exceptionOrNull()
        }
        return fallback?.let { Result.success(it) } ?: Result.failure(last ?: Exception("没有取到用户详情"))
    }

    suspend fun addFriendGroup(name: String): Result<Unit> = callUnit("$SC/im/addMyGroup.do", "groupName" to name)
    suspend fun deleteFriendGroup(groupId: String): Result<Unit> = callUnit("$SC/im/deleteMyGroup.do", "groupId" to groupId)

    /**
     * 官方 IMSendFriendApplyActivity 用 queryFriendDetail 返回的 UserDetailEntity.code 作为目标编号，
     * 且自我介绍默认「我是+当前用户名」、不能为空。这里先取详情再发申请，避免把学号当 code 导致 fail。
     */
    suspend fun applyFriend(userCode: String, userType: String, remark: String = ""): Result<Unit> {
        // 官方必须先拿 queryFriendDetail 的 code/userType 再发申请；详情失败时再用 querySetDetail 兜底。
        val detail = friendDetail(userCode, userType).getOrElse {
            friendProfile(userCode).getOrElse { return Result.failure(it) }
        }
        val targets = listOf(detail.code, detail.userCode, userCode).filter { it.isNotBlank() }.distinct()
        if (targets.isEmpty()) return Result.failure(Exception("没有取到用户编号"))
        // code/userType 在官方包里一个来自详情、一个来自列表，任一为空都会让服务端只回 fail；逐个可用组合重试。
        val types = listOf(detail.userType, userType, school.userType()).filter { it.isNotBlank() }.distinct().ifEmpty { listOf("") }
        val intro = remark.ifBlank { "我是" + school.userName() }.take(20)
        var lastError: Throwable? = null
        for (target in targets) {
            for (type in types) {
                val result = callUnit(
                    "$SC/im/addFriend.do", "userCode" to target, "userType" to type, "addType" to "0", "beforeGroupId" to "", "remark" to intro,
                )
                if (result.isSuccess) return result
                lastError = result.exceptionOrNull()
            }
        }
        return Result.failure(lastError ?: Exception("加好友失败"))
    }

    suspend fun acceptFriend(userCode: String, userType: String, groupId: String): Result<Unit> = callUnit(
        "$SC/im/addFriend.do", "userCode" to userCode, "userType" to userType, "addType" to "1", "beforeGroupId" to groupId, "remark" to "",
    )

    suspend fun deleteFriend(friendCode: String): Result<Unit> = callUnit("$SC/im/deleteFriend.do", "friendCode" to friendCode)

    /** 移动好友：官方是 newMyGroup（写入目标分组）+ removeMyGroup（从原分组删）两条。 */
    suspend fun moveFriend(friendCode: String, oldGroupId: String, newGroupId: String, newGroupName: String): Result<Unit> {
        val first = callUnit("$SC/im/newMyGroup.do", "friendCode" to friendCode, "oldGroupId" to oldGroupId, "groupName" to newGroupName)
        if (first.isFailure) return first
        return callUnit("$SC/im/removeMyGroup.do", "friendCode" to friendCode, "oldGroupId" to oldGroupId, "newGroupId" to newGroupId)
    }

    // ── 群聊管理 / 群公告 ───────────────────────────────────────────────────

    data class GroupMember(
        val userCode: String, val userType: String, val name: String, val nickname: String,
        val role: String, val roleName: String, val isOwner: Boolean, val avatar: String,
    )
    data class GroupDetail(
        val groupId: String, val imGroupId: String, val groupName: String, val groupType: String,
        val ownerName: String, val deptName: String, val createUserName: String, val createDate: String,
        val notice: String, val role: String, val members: List<GroupMember>,
    )
    data class GroupNotice(val id: String, val groupId: String, val content: String, val createDate: String, val createUser: String, val createUserName: String, val fileAddress: String)

    suspend fun groupDetail(groupId: String, groupType: String, imGroupId: String): Result<GroupDetail> = call(
        "$SC/im/groupDetail.do", "imGroupId" to imGroupId, "groupType" to groupType, "groupId" to groupId,
    ) { root ->
        val d = root.optJSONObject("data") ?: JSONObject()
        val members = mutableListOf<GroupMember>()
        arr(d, "members").forEach { bucket ->
            val nested = bucket.optJSONArray("mailListGroupShowVoList")
            if (nested != null) {
                for (i in 0 until nested.length()) nested.optJSONObject(i)?.let { members += it.toGroupMember(bucket.text("role"), bucket.text("roleName"), bucket.optBoolean("isOwner")) }
            } else members += bucket.toGroupMember(bucket.text("role"), bucket.text("roleName"), bucket.optBoolean("isOwner"))
        }
        GroupDetail(
            groupId = d.text("groupId"), imGroupId = d.text("imGroupId"), groupName = d.text("groupName"), groupType = d.text("groupType"),
            ownerName = d.text("ownerName", "createUserName", "instructorName"), deptName = d.text("deptName"),
            createUserName = d.text("createUserName"), createDate = d.text("createDate"), notice = d.text("groupNotice"),
            role = d.text("role"), members = members,
        )
    }

    suspend fun groupInfo(imGroupId: String): Result<JSONObject?> = call("$SC/im/queryGroup.do", "imGroupId" to imGroupId) { root -> root.optJSONObject("data") }

    suspend fun queryGroupMembers(groupId: String, groupType: String): Result<List<GroupMember>> = call(
        "$SC/im/queryMembers.do", "groupType" to groupType, "groupId" to groupId, "type" to "1",
    ) { root -> objects(root, "data").map { it.toGroupMember(it.text("role"), it.text("roleName"), it.optBoolean("isOwner")) } }

    suspend fun groupNotices(groupId: String): Result<List<GroupNotice>> = call("$SC/im/listGroupNotice.do", "groupId" to groupId) { root ->
        objects(root, "data").map {
            GroupNotice(it.text("id"), it.text("groupId"), it.text("content"), it.text("createDate"), it.text("createUser"), it.text("createUserName"), it.text("fileAddress"))
        }
    }

    suspend fun groupNoticeDetail(id: String): Result<GroupNotice> = call("$SC/im/groupNoticeDetail.do", "id" to id) { root ->
        val d = root.optJSONObject("data") ?: JSONObject()
        GroupNotice(d.text("id"), d.text("groupId"), d.text("content"), d.text("createDate"), d.text("createUser"), d.text("createUserName"), d.text("fileAddress"))
    }

    suspend fun createGroupNotice(groupId: String, content: String): Result<Unit> = callUnit("$SC/im/createGroupNotice.do", "groupId" to groupId, "content" to content)
    suspend fun deleteGroupNotice(id: String): Result<Unit> = callUnit("$SC/im/deleteGroupNotice.do", "id" to id)
    suspend fun updateGroupName(groupId: String, groupType: String, imGroupId: String, name: String): Result<Unit> = callUnit(
        "$SC/im/updateGroupName.do", "groupId" to groupId, "groupName" to name, "groupType" to groupType, "imGroupId" to imGroupId,
    )
    suspend fun setGroupAdmin(userCode: String, groupId: String, groupType: String, imGroupId: String, admin: Boolean): Result<Unit> = callUnit(
        "$SC/im/setAdministrators.do", "userCode" to userCode, "groupType" to groupType, "groupId" to groupId, "imGroupId" to imGroupId, "bs" to if (admin) "1" else "0",
    )
    suspend fun leaveGroup(groupId: String, groupType: String, imGroupId: String): Result<Unit> = callUnit(
        "$SC/im/removeMember.do", "groupType" to groupType, "groupId" to groupId, "imGroupId" to imGroupId,
    )
    suspend fun deleteGroup(groupId: String, groupType: String, imGroupId: String): Result<Unit> = callUnit(
        "$SC/im/deleteGroup.do", "groupType" to groupType, "groupId" to groupId, "imGroupId" to imGroupId,
    )
    suspend fun addGroupMember(groupId: String, groupType: String, imGroupId: String, members: List<Pair<String, String>>): Result<Unit> =
        callUnit("$SC/im/addMember.do", "groupType" to groupType, "groupId" to groupId, "imGroupId" to imGroupId, "memberInfo" to memberJson(members))
    suspend fun removeGroupMember(groupId: String, groupType: String, imGroupId: String, members: List<Pair<String, String>>): Result<Unit> =
        callUnit("$SC/im/removeMembers.do", "groupType" to groupType, "groupId" to groupId, "imGroupId" to imGroupId, "memberInfo" to memberJson(members))
    suspend fun createGroup(name: String, members: List<Pair<String, String>>): Result<Unit> =
        callUnit("$SC/im/createGroup.do", "groupName" to name, "memberInfo" to memberJson(members))

    /** 官方首页 getServiceList：服务目录，字段名与常用服务略有不同。 */
    suspend fun officialServices(): Result<List<ServiceHit>> = call(
        "$SC/homePage/getServiceList.do",
    ) { root ->
        School.objects(root).map { o ->
            ServiceHit(
                id = o.optString("serviceId"),
                name = o.optString("infoName").ifBlank { o.optString("name") },
                target = o.optString("sjdfwdz").ifBlank { o.optString("fwdz") },
                icon = o.optString("tpUrl"),
                jumpType = o.optInt("sfysfw", 0),
                parentFlag = o.optString("parentFlag"),
            )
        }
    }

    /** 官方启动计数：AXXFragment 每次刷新上报一次，结果只存本机。 */
    suspend fun arithmetic(): Result<Int> = call("${School.MAIN}/intell-service/tfidf/getArithmetic") { root ->
        root.optString("data", "1").toIntOrNull() ?: 1
    }

    /** 官方考勤平台的最新活动提醒：只带 token=学号_access_token，不混主站身份字段。 */
    suspend fun newActivity(): Result<ActivityBrief> {
        val userCode = school.userCode()
        val token = school.token()
        if (userCode.isBlank() || token.isBlank()) return Result.failure(Exception("先登录再查活动"))
        val root = school.postExact(
            "https://kq.aiit.edu.cn/studentMobile/queryNewActivity.do",
            listOf("token" to userCode + "_" + token),
        ).getOrElse { return Result.failure(it) }
        val data = root.optJSONObject("data") ?: return Result.failure(Exception("活动结构不对"))
        val a = data.optJSONObject("activityVo") ?: return Result.failure(Exception("没有活动数据"))
        return Result.success(
            ActivityBrief(
                id = a.optString("id"),
                name = a.optString("activityName"),
                reserveState = a.optString("reserveState"),
            ),
        )
    }

    // ── 其他官方接口 ───────────────────────────────────────────────────────

    /** checkServiceVersion 的 data 是字符串："0" 表示服务已下线，官方改跳服务指南。 */
    suspend fun checkServiceVersion(serviceId: String): Result<String> = call(
        "$SC/appService/checkServiceVersion.do", "serviceId" to serviceId,
    ) { root -> root.opt("data")?.toString().orEmpty() }

    /** 首页底部服务模块；官方实际调用不带 typeNo，data 是数组。 */
    suspend fun bottomServices(): Result<List<BottomService>> = call(
        "$SC/appService/getHomeActivityInfoByTypeNo.do",
    ) { root ->
        School.objects(root).map { o ->
            BottomService(
                name = o.optString("name"),
                jumpUrl = o.optString("jumpUrl"),
                typeNo = o.optString("typeNo"),
                activityNum = o.optString("activityNum"),
                newFlag = o.optString("newFlag"),
                picAddress = o.optString("picAddress"),
            )
        }
    }

    suspend fun groupMsgAuthority(url: String): Result<Boolean> = call("$SC/groupMsg/groupMsgAuthority.do", "url" to url) { root ->
        root.optBoolean("flag", true)
    }

    /** 上报版本/设备信息。version 与 versionCode 固定用官方安小信 2.0.5(79)，不暴露本 App 的版本号。 */
    suspend fun updateUserVersion(systemType: String = "1", systemVersion: String = android.os.Build.VERSION.RELEASE, model: String = android.os.Build.MODEL): Result<Unit> = callUnit(
        "$SC/userLogin/updateUserVersion.do", "version" to OfficialClientVersion.NAME, "versionCode" to OfficialClientVersion.CODE, "systemType" to systemType, "systemVersion" to systemVersion, "model" to model,
    )

    /** 官方首页旧课表：data 是对象 {week,classWeek,timeTableVo:[...]}，不是数组。 */
    suspend fun officialTimetable(): Result<OfficialTimetable> = call("$SC/appService/timeTable.do") { root ->
        val data = root.optJSONObject("data") ?: org.json.JSONObject()
        val slots = data.optJSONArray("timeTableVo")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { o ->
                    OfficialTimetableSlot(
                        name = o.optString("name"),
                        course = o.optString("KCMC"),
                        teacher = o.optString("JSMC"),
                        startSection = o.optString("KSJC"),
                        endSection = o.optString("JSJC"),
                        time = o.optString("SKSJ"),
                        address = o.optString("address"),
                    )
                }
            }
        }.orEmpty()
        OfficialTimetable(
            week = data.optString("week"),
            classWeek = data.optString("classWeek"),
            slots = slots,
        )
    }

    // ── 内部：报文适配 ─────────────────────────────────────────────────────

    private suspend fun <T> call(url: String, vararg fields: Pair<String, String>, parse: (JSONObject) -> T): Result<T> {
        val root = school.post(url, *fields).getOrElse { return Result.failure(it) }
        return runCatching { parse(root) }.recoverCatching { throw Exception("回来的结构不对：${it.message ?: "字段缺失"}") }
    }

    private suspend fun <T> callGet(url: String, vararg fields: Pair<String, String>, parse: (JSONObject) -> T): Result<T> {
        val root = school.get(url, *fields).getOrElse { return Result.failure(it) }
        return runCatching { parse(root) }.recoverCatching { throw Exception("回来的结构不对：${it.message ?: "字段缺失"}") }
    }

    private suspend fun callUnit(url: String, vararg fields: Pair<String, String>): Result<Unit> {
        val root = school.post(url, *fields).getOrElse { return Result.failure(it) }
        return Result.success(Unit)
    }

    private fun memberJson(members: List<Pair<String, String>>): String {
        val arr = JSONArray()
        members.forEach { (code, type) -> arr.put(JSONObject().put("userCode", code).put("userType", type)) }
        return arr.toString()
    }

    private fun objects(root: JSONObject, key: String): List<JSONObject> {
        val d = root.opt(key)
        return when (d) {
            is JSONArray -> (0 until d.length()).mapNotNull { d.optJSONObject(it) }
            is JSONObject -> {
                val nested = d.optJSONArray(key) ?: d.optJSONArray("data")
                if (nested != null) {
                    (0 until nested.length()).mapNotNull { nested.optJSONObject(it) }
                } else {
                    // 官方 queryNewFriends 的 data 有时是 JSON 字符串，里面还套一层 {"data":"[...]"}
                    val text = d.optString("data")
                    if (text.isNotBlank()) objects(JSONObject().put("data", text), "data") else listOf(d)
                }
            }
            is String -> {
                val text = d.trim()
                when {
                    text.startsWith("[") -> runCatching { JSONArray(text) }.getOrNull()
                        ?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
                    text.startsWith("{") -> objects(JSONObject(text), "data")
                    else -> emptyList()
                }
            }
            else -> emptyList()
        }
    }

    private fun dataObject(root: JSONObject): JSONObject {
        val raw = root.opt("data")
        return when (raw) {
            is JSONObject -> raw
            is String -> runCatching { JSONObject(raw) }.getOrNull() ?: JSONObject()
            else -> JSONObject()
        }
    }

    private fun profileFrom(d: JSONObject): FriendProfile = FriendProfile(
        userCode = d.text("userCode", "code"), name = d.text("xm", "name"), nickname = d.text("nc"),
        groupId = d.text("groupId"), groupName = d.text("groupName"), avatar = d.text("tx"),
        phone = d.text("lxfs"), college = d.text("yx"), gender = d.text("xb"), title = d.text("bjzw"), email = d.text("email"),
        code = d.text("code", "userCode"), userType = d.text("userType"),
    )

    private fun arr(o: JSONObject, key: String): List<JSONObject> {
        val a = o.optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private fun JSONObject.text(vararg keys: String): String {
        keys.forEach { k -> val v = opt(k); if (v != null && v != JSONObject.NULL && v.toString().isNotBlank()) return v.toString() }
        return ""
    }

    private fun JSONObject.toNews(): News {
        val urls = opt("urlList")
        val first = when (urls) {
            is JSONArray -> urls.optString(0)
            is String -> urls.split(",").firstOrNull().orEmpty()
            else -> ""
        }
        return News(
            id = text("id"), title = text("bt", "title"), summary = text("contentExceptPic", "content"),
            source = text("publishPerson", "source"), publishedAt = text("publishTime", "date"),
            imageUrl = text("contentExceptImg"), url = first,
        )
    }

    private fun JSONObject.toPost(): Post {
        val imgs = optJSONArray("imgs")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } } } ?: emptyList()
        return Post(
            id = text("id"), type = text("type"), title = text("title"), summary = text("contentExceptImg", "content"),
            author = text("nickName", "publish_person"), groupName = text("groupName"), publishedAt = text("publishDate"),
            images = imgs, likes = optInt("notice_likes", 0), comments = optInt("notice_remark", 0), liked = optBoolean("upvoted", false),
        )
    }

    private fun JSONObject.toFriend(): FriendUser = FriendUser(
        userCode = text("userCode", "friendCode", "code"), userType = text("userType"),
        name = text("name", "xm"), nickname = text("nc", "remark"), department = text("zzjg", "dwName", "department"),
        avatar = text("tx"), groupId = text("groupId"), groupName = text("groupName"),
        friendState = text("friendState"), newFriend = optBoolean("newFriend", false),
    )

    private fun JSONObject.toGroupMember(role: String = "", roleName: String = "", owner: Boolean = false): GroupMember = GroupMember(
        userCode = text("userCode"), userType = text("userType"), name = text("name", "xm"), nickname = text("nc", "remark"),
        role = text("role").ifBlank { role }, roleName = text("roleName").ifBlank { roleName },
        isOwner = optBoolean("isOwner", owner), avatar = text("tx"),
    )

    private companion object {
        const val SC = School.SCPS
    }
}
