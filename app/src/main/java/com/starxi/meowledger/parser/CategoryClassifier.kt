package com.starxi.meowledger.parser

import com.starxi.meowledger.data.CategoryRuleEntity
import com.starxi.meowledger.data.TransactionType

object CategoryClassifier {

    val defaultBuiltInRules: List<CategoryRuleEntity> = listOf(
        // 奶茶零食
        rule("瑞幸", "奶茶零食"), rule("星巴克", "奶茶零食"), rule("喜茶", "奶茶零食"),
        rule("霸王茶姬", "奶茶零食"), rule("茶百道", "奶茶零食"), rule("蜜雪冰城", "奶茶零食"),
        rule("古茗", "奶茶零食"), rule("奈雪", "奶茶零食"), rule("库迪", "奶茶零食"),
        rule("一点点", "奶茶零食"), rule("沪上阿姨", "奶茶零食"), rule("书亦", "奶茶零食"),
        rule("幸运咖", "奶茶零食"), rule("蜜雪", "奶茶零食"),
        rule("奶茶", "奶茶零食"), rule("咖啡", "奶茶零食"), rule("蛋糕", "奶茶零食"),
        rule("烘焙", "奶茶零食"), rule("零食", "奶茶零食"), rule("甜品", "奶茶零食"),
        rule("好利来", "奶茶零食"), rule("鲍师傅", "奶茶零食"),
        // 餐饮
        rule("美团外卖", "餐饮"), rule("饿了么", "餐饮"), rule("肯德基", "餐饮"),
        rule("拼好饭", "餐饮"), rule("塔斯汀", "餐饮"), rule("华莱士", "餐饮"),
        rule("美团", "餐饮"), rule("抖音生活服务", "餐饮"),
        rule("麦当劳", "餐饮"), rule("必胜客", "餐饮"), rule("海底捞", "餐饮"),
        rule("萨莉亚", "餐饮"), rule("烧烤", "餐饮"), rule("火锅", "餐饮"),
        rule("面馆", "餐饮"), rule("小面", "餐饮"), rule("粉店", "餐饮"),
        rule("米线", "餐饮"), rule("冒菜", "餐饮"), rule("麻辣烫", "餐饮"),
        rule("黄焖鸡", "餐饮"), rule("沙县", "餐饮"), rule("快餐", "餐饮"),
        rule("餐厅", "餐饮"), rule("饭店", "餐饮"), rule("食堂", "餐饮"),
        rule("早餐", "餐饮"), rule("午餐", "餐饮"), rule("晚饭", "餐饮"),
        rule("午饭", "餐饮"), rule("夜宵", "餐饮"), rule("餐馆", "餐饮"),
        rule("干饭", "餐饮"), rule("包子", "餐饮"), rule("饺子", "餐饮"),
        // 交通
        rule("滴滴", "交通"), rule("高德打车", "交通"), rule("花小猪", "交通"),
        rule("曹操出行", "交通"), rule("T3出行", "交通"), rule("美团打车", "交通"),
        rule("地铁", "交通"), rule("轨道交通", "交通"), rule("公交", "交通"),
        rule("乘车码", "交通"), rule("12306", "交通"), rule("铁路", "交通"),
        rule("高铁", "交通"), rule("携程", "交通"), rule("飞猪", "交通"),
        rule("去哪儿", "交通"), rule("哈啰", "交通"), rule("青桔", "交通"),
        rule("加油", "交通"), rule("中石化", "交通"), rule("中石油", "交通"),
        rule("特来电", "交通"), rule("星星充电", "交通"), rule("充电桩", "交通"),
        rule("高德", "交通"), rule("ETC", "交通"),
        rule("停车", "交通"), rule("打车", "交通"),
        // 购物
        rule("淘宝", "购物"), rule("天猫", "购物"), rule("京东", "购物"),
        rule("拼多多", "购物"), rule("唯品会", "购物"), rule("得物", "购物"),
        rule("闲鱼", "购物"), rule("小红书", "购物"), rule("抖音商城", "购物"),
        rule("优衣库", "购物"), rule("名创优品", "购物"), rule("无印良品", "购物"),
        rule("手办", "购物"), rule("谷子", "购物"), rule("二次元", "购物"),
        // 日用
        rule("超市", "日用"), rule("便利店", "日用"), rule("罗森", "日用"),
        rule("全家", "日用"), rule("7-11", "日用"), rule("711", "日用"),
        rule("美宜佳", "日用"), rule("盒马", "日用"), rule("永辉", "日用"),
        rule("沃尔玛", "日用"), rule("山姆", "日用"), rule("大润发", "日用"),
        rule("朴朴", "日用"), rule("叮咚买菜", "日用"), rule("屈臣氏", "日用"),
        rule("胖东来", "日用"), rule("中通", "日用"), rule("圆通", "日用"),
        rule("韵达", "日用"), rule("申通", "日用"), rule("极兔", "日用"),
        rule("理发", "日用"), rule("快递", "日用"), rule("顺丰", "日用"),
        rule("菜鸟", "日用"),
        // 娱乐
        rule("哔哩哔哩", "娱乐"), rule("B站", "娱乐"), rule("bilibili", "娱乐"),
        rule("米哈游", "娱乐"), rule("原神", "娱乐"), rule("星穹铁道", "娱乐"),
        rule("绝区零", "娱乐"), rule("Steam", "娱乐"), rule("腾讯游戏", "娱乐"),
        rule("网易游戏", "娱乐"), rule("王者荣耀", "娱乐"), rule("电影", "娱乐"),
        rule("猫眼", "娱乐"), rule("淘票票", "娱乐"), rule("网易云音乐", "娱乐"),
        rule("QQ音乐", "娱乐"), rule("爱奇艺", "娱乐"), rule("腾讯视频", "娱乐"),
        rule("KTV", "娱乐"), rule("网吧", "娱乐"), rule("游戏", "娱乐"),
        rule("App Store", "娱乐"), rule("Apple", "娱乐"), rule("腾讯充值", "娱乐"),
        // 通讯
        rule("中国移动", "通讯"), rule("中国联通", "通讯"), rule("中国电信", "通讯"),
        rule("话费", "通讯"), rule("流量", "通讯"), rule("宽带", "通讯"),
        // 住房
        rule("房租", "住房"), rule("电费", "住房"), rule("水费", "住房"),
        rule("燃气", "住房"), rule("物业", "住房"), rule("国网", "住房"),
        // 医疗
        rule("医院", "医疗"), rule("药房", "医疗"), rule("药店", "医疗"),
        rule("诊所", "医疗"), rule("体检", "医疗"), rule("牙科", "医疗"),
        rule("挂号", "医疗"), rule("美团买药", "医疗"),
        // 学习
        rule("书店", "学习"), rule("当当", "学习"), rule("课程", "学习"),
        rule("文具", "学习"), rule("打印", "学习"), rule("学费", "学习"),
        // 宠物
        rule("宠物", "宠物"), rule("猫粮", "宠物"), rule("猫砂", "宠物"),
        rule("狗粮", "宠物"),
        // 转账与红包支出
        rule("转账", "转账"),
        rule("发红包", "转账"),
        // 收入规则
        rule("工资", "工资", TransactionType.INCOME),
        rule("薪资", "工资", TransactionType.INCOME),
        rule("发薪", "工资", TransactionType.INCOME),
        rule("奖金", "工资", TransactionType.INCOME),
        rule("兼职", "兼职", TransactionType.INCOME),
        rule("稿费", "兼职", TransactionType.INCOME),
        rule("红包", "红包", TransactionType.INCOME),
        rule("退款", "退款", TransactionType.INCOME),
        rule("退回", "退款", TransactionType.INCOME),
        rule("收益", "理财", TransactionType.INCOME),
        rule("利息", "理财", TransactionType.INCOME),
        rule("分红", "理财", TransactionType.INCOME)
    )

    private fun rule(
        keyword: String,
        category: String,
        type: String = TransactionType.EXPENSE
    ) = CategoryRuleEntity(
        keyword = keyword,
        category = category,
        type = type,
        isBuiltIn = true,
        priority = 100
    )

    fun classify(
        merchant: String,
        rawText: String,
        type: String,
        rules: List<CategoryRuleEntity>
    ): String {
        val haystack = "$merchant $rawText".lowercase()
        val sorted = rules
            .filter { it.type == type }
            .sortedWith(
                compareBy<CategoryRuleEntity> { it.isBuiltIn }
                    .thenBy { it.priority }
                    .thenByDescending { it.keyword.length }
            )

        for (r in sorted) {
            val kw = r.keyword.trim().lowercase()
            if (kw.isNotEmpty() && haystack.contains(kw)) {
                return r.category
            }
        }
        if (type == TransactionType.EXPENSE && (haystack.contains("转账") || haystack.contains("红包"))) {
            return "转账"
        }
        if (type == TransactionType.INCOME && haystack.contains("红包")) {
            return "红包"
        }
        return if (type == TransactionType.INCOME) "收款" else "其他"
    }
}
