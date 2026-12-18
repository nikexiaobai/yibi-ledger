package com.yibi.ledger.domain

object DefaultCategories {
    val EXPENSE_FOOD = "exp_food"
    val EXPENSE_TRANSPORT = "exp_transport"
    val EXPENSE_SHOPPING = "exp_shopping"
    val EXPENSE_HOME = "exp_home"
    val EXPENSE_FUN = "exp_fun"
    val EXPENSE_HEALTH = "exp_health"
    val EXPENSE_STUDY = "exp_study"
    val EXPENSE_SOCIAL = "exp_social"
    val EXPENSE_OTHER = "exp_other"

    val INCOME_SALARY = "inc_salary"
    val INCOME_BONUS = "inc_bonus"
    val INCOME_INVEST = "inc_invest"
    val INCOME_PARTTIME = "inc_parttime"
    val INCOME_GIFT = "inc_gift"
    val INCOME_OTHER = "inc_other"

    val COLOR_CHOICES: List<Long> = MineralPalette.CHOICES

    val DEFAULT_CATEGORIES: List<Category> = listOf(
        category(
            id = EXPENSE_FOOD,
            name = "餐饮",
            type = EntryType.EXPENSE,
            glyph = "食",
            color = MineralPalette.CINNABAR,
            order = 0,
            keywords = """
                早餐 早饭 早点 午餐 午饭 中饭 晚餐 晚饭 夜宵 宵夜 外卖 食堂 吃饭 饭馆 饭店
                餐厅 餐馆 快餐 盒饭 盖饭 炒菜 面条 拉面 炸酱面 牛肉面 米粉 米线 螺蛳粉 饺子
                包子 馒头 粥 米饭 火锅 烧烤 烤肉 麻辣烫 冒菜 串串 小吃 零食 水果 蔬菜 买菜
                菜市场 菜场 奶茶 咖啡 饮料 可乐 雪碧 矿泉水 果汁 蛋糕 面包 甜品 甜点 冰淇淋
                雪糕 汉堡 炸鸡 披萨 薯条 寿司 三明治 聚餐 下午茶 星巴克 瑞幸 蜜雪 喜茶 奈雪
                霸王茶姬 茶百道 古茗 麦当劳 肯德基 kfc 必胜客 海底捞 啤酒 白酒 红酒 喝酒
                茶叶 早餐店 自助餐 烤肉店 奶茶店 咖啡店 吃面 吃粉 饭 下午茶店 小笼包 煎饼
                豆浆 油条 卤味 鸭脖 坚果 酸奶 牛奶 泡面 方便面 零食店 买水 纯净水 饮用水
                桶装水 山药 苹果 香蕉 橘子 橙子 葡萄 西瓜 草莓 蓝莓 梨 桃子 芒果 菠萝
                柠檬 樱桃 柚子 火龙果 猕猴桃 车厘子 圣女果 番茄 西红柿 鸡蛋 豆腐 土豆
                黄瓜 白菜 青菜 菠菜 生菜 茄子 辣椒 青椒 萝卜 玉米 红薯 南瓜 猪肉 牛肉
                鸡肉 羊肉 排骨 蘑菇 金针菇 粉条 大米 面粉 食用油 酱油 醋 盐 调料
                五花肉 瘦肉 腊肉 火腿 培根 鸡翅 鸡腿 鸭肉 鱼丸 虾仁 螃蟹
                拿铁 美式 卡布奇诺 摩卡 肉 米 油 面 鱼 虾 八角 桂皮 香叶 花椒 孜然 大料
                五香粉 卤肉 烧腊 肠粉 生煎 锅贴 馄饨 云吞 花卷 手抓饼 肉夹馍 麻辣香锅
                小米粥 牛肉面 煎饼果子 烤冷面 酸辣粉 盖浇饭 沙拉 轻食 库迪 沪上阿姨 麦咖啡
                饮品 奶盖 柠檬茶 气泡水 咖啡豆 汉堡王 萨莉亚 餐费 饭钱 饭卡 餐补消费 瓶水 杯水 纯净水
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_TRANSPORT,
            name = "交通",
            type = EntryType.EXPENSE,
            glyph = "行",
            color = MineralPalette.AZURITE,
            order = 1,
            keywords = """
                打车 滴滴 出租车 的士 网约车 地铁 公交 公交车 巴士 高铁 火车 动车 机票 飞机
                机场大巴 加油 油费 汽油 停车 停车费 过路费 高速费 高速 共享单车 单车 骑行
                车票 船票 交通卡 交通卡充值 洗车 保养 违章 充电桩 代驾 拼车 顺风车 快车
                专车 租车 轮渡 地铁卡 公交卡 火车票 高铁票 汽车票 船 加油费 修车 轮胎
                加满油 加满 打的 网约车费 高速通行费
                坐车 打车费 出租车费 地铁票 公交费 公共汽车 通勤 车费 路费 过桥费 小黄车
                哈啰单车 美团单车 共享电单车 电动车充电 汽车充电 加油站 油钱 停车场 停车费 动车票
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_SHOPPING,
            name = "购物",
            type = EntryType.EXPENSE,
            glyph = "购",
            color = MineralPalette.INDIGO,
            order = 2,
            keywords = """
                衣服 上衣 裤子 裙子 外套 羽绒服 毛衣 衬衫 鞋 鞋子 运动鞋 靴子 包包 背包
                钱包 帽子 袜子 内衣 睡衣 化妆品 护肤品 护肤 口红 香水 面膜 洗面奶 防晒霜
                日用品 纸巾 洗发水 沐浴露 牙膏 牙刷 洗衣液 超市 便利店 网购 淘宝 京东
                拼多多 抖音商城 数码 手机 耳机 充电器 数据线 充电宝 电脑 笔记本电脑 平板
                家电 电饭煲 吹风机 饰品 首饰 手表 眼镜 美甲 理发 剪头发 玩具 手办
                盲盒 生活用品 购物 买东西 逛街 商场 优衣库 宜家 无印良品 名创优品 鲜花
                花束 衣服鞋帽 彩妆 洗衣机 冰箱 空调 电视 键盘 鼠标 显示器 相机 耳环 项链 戒指 手链 手镯
                文具盒 书包 行李箱 雨伞 水杯 保温杯 锅 碗 餐具 四件套 毛巾 浴巾
                苹果手机 苹果电脑 苹果平板 华为手机 小米手机 手机壳 手机膜 数据线
                iphone ipad macbook airpods 华为 小米
                抽纸 卷纸 卫生纸 垃圾袋 洗衣粉 洗洁精 洗手液 香皂 牙线 剃须刀 洗发露
                洗护 卫生巾 纸尿裤 洗漱用品 杯子 插线板 小米手环 智能手表 保护壳 贴膜 收纳盒 充电线 电池
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_HOME,
            name = "居住",
            type = EntryType.EXPENSE,
            glyph = "居",
            color = MineralPalette.OCHRE,
            order = 3,
            keywords = """
                房租 租金 租房 房贷 月供 水电 水电费 水费 电费 燃气 燃气费 煤气 煤气费
                天然气 物业 物业费 宽带 宽带费 网费 话费 手机费 手机充值 话费充值 取暖费
                暖气费 暖气 装修 维修 家政 保洁 搬家 家具 家居 床品 床单 被套 枕头 车位
                停车位 电梯费 垃圾费 有线电视 有线费 房租水电 押金 公寓 酒店 民宿 水电气
                电费充值 燃气充值 充电费 家居用品 居住 宿舍费 住宿费 住店 流量 流量包
                手机流量
                手机话费 电话费 流量费 水电煤 水电燃气 供暖费 物业管理费 家电维修 洗衣机维修
                空调维修 下水道疏通 房屋租金 租房押金 房屋中介费
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_FUN,
            name = "娱乐",
            type = EntryType.EXPENSE,
            glyph = "乐",
            color = MineralPalette.ROUGE,
            order = 4,
            keywords = """
                电影 电影票 游戏 游戏充值 游戏皮肤 点卡 会员 视频会员 音乐会员 爱奇艺
                腾讯视频 优酷 哔哩哔哩 b站 网易云音乐 网易云 qq音乐 spotify netflix ktv
                唱歌 酒吧 旅游 旅行 门票 景点 演出 演唱会 展览 桌游 剧本杀 密室 密室逃脱
                健身 健身房 运动 羽毛球 篮球 游泳 按摩 足疗 洗浴 温泉 茶馆 抓娃娃 动物园
                游乐园 拍照 写真 露营 滑雪 钓鱼 订阅 视频 追剧 游戏厅 电玩城 卡丁车 台球
                保龄球 爬山 徒步 娱乐 电影卡 会员充值 游乐场 海洋馆 博物馆 音乐会 话剧
                看演出 展览票 话剧票 音乐节 门票费 电影院 唱歌房 电玩 健身卡 瑜伽
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_HEALTH,
            name = "医疗",
            type = EntryType.EXPENSE,
            glyph = "医",
            color = MineralPalette.PINE,
            order = 5,
            keywords = """
                医院 挂号 看病 门诊 急诊 住院 手术 买药 药店 药品 感冒药 退烧药 消炎药
                体检 牙科 看牙 洗牙 补牙 眼科 配镜 疫苗 核酸 医疗 诊所 中医 针灸 理疗
                创可贴 体温计 口罩 保健品 维生素 钙片 心理咨询 药 医药费 检查费 化验
                复诊 拔牙 种牙 隐形牙套 雾化 医保 住院费 治疗费 药费 看病买药 牙医 眼药水
                挂号费 医院检查 药房 牙齿矫正 牙齿检查 体检费 诊疗费 医疗费 配药
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_STUDY,
            name = "学习",
            type = EntryType.EXPENSE,
            glyph = "学",
            color = MineralPalette.MOSS,
            order = 6,
            keywords = """
                买书 图书 书籍 书店 教材 课本 文具 笔记本 钢笔 中性笔 签字笔 圆珠笔 铅笔
                本子 打印 打印费 复印 资料 课程 网课 培训 学费 考试 报名费 托福 雅思
                四六级 考研 考公 学习 知识付费 得到 知乎盐选 上课 辅导班 练习册 试卷 书
                书法 绘画课 钢琴课 吉他课 舞蹈课 编程课 订阅课程 词典 电子书 kindle 自习
                文具店 书本 教材费 培训费 补习 补习班 网课费 课程费 学习资料
                资料费 考试费 复印费 学杂费 教辅 讲义 在线课程 自习室 买笔 支笔
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_SOCIAL,
            name = "人情",
            type = EntryType.EXPENSE,
            glyph = "礼",
            color = MineralPalette.WALNUT,
            order = 7,
            keywords = """
                礼物 礼品 生日礼物 节日礼物 送人 送朋友 送爸妈 给爸妈 给父母 孝敬 红包
                发红包 包红包 给红包 随礼 份子钱 礼金 结婚礼金 满月酒 乔迁 请客 请吃饭
                请朋友 压岁钱 伴手礼 喜糖 探望 看病人 探病 买花送人 情人节礼物 母亲节礼物
                父亲节礼物 生日蛋糕 随份子 喜酒 寿礼 给长辈 人情 份子 红包钱 送礼
            """.trimIndent(),
        ),
        category(
            id = EXPENSE_OTHER,
            name = "其他",
            type = EntryType.EXPENSE,
            glyph = "杂",
            color = MineralPalette.INK_GRAY,
            order = 8,
            keywords = """
                其他 其它 快递 快递费 邮费 运费 罚款 手续费 捐赠 捐款 公益 彩票 刮刮乐
                丢失 杂项 生活杂费 服务费 证件 办证 签证费 公证 跑腿费 杂费
            """.trimIndent(),
        ),
        category(
            id = INCOME_SALARY,
            name = "工资",
            type = EntryType.INCOME,
            glyph = "薪",
            color = MineralPalette.PINE,
            order = 0,
            keywords = """
                工资 薪水 薪资 发工资 月薪 底薪 基本工资 工资到账 薪酬 工资条 补发工资
                薪水到账 发薪水 发薪资
            """.trimIndent(),
        ),
        category(
            id = INCOME_BONUS,
            name = "奖金",
            type = EntryType.INCOME,
            glyph = "奖",
            color = MineralPalette.OCHRE,
            order = 1,
            keywords = """
                奖金 年终奖 绩效 提成 佣金 奖励 全勤奖 项目奖 季度奖 十三薪 绩效奖金
                年终奖金 优秀员工奖
            """.trimIndent(),
        ),
        category(
            id = INCOME_INVEST,
            name = "理财",
            type = EntryType.INCOME,
            glyph = "财",
            color = MineralPalette.INDIGO,
            order = 2,
            keywords = """
                理财 利息 收益 基金 股票 分红 余额宝 定期 债券 投资回报 股息 基金收益
                理财收益 股票收益 国债 存款利息 基金分红 投资分红
            """.trimIndent(),
        ),
        category(
            id = INCOME_PARTTIME,
            name = "兼职",
            type = EntryType.INCOME,
            glyph = "兼",
            color = MineralPalette.PLUM,
            order = 3,
            keywords = """
                兼职 外快 副业 私活 稿费 接单 跑腿收入 代驾收入 设计费 咨询费 课时费
                翻译费 兼职收入 直播收入 副业收入
            """.trimIndent(),
        ),
        category(
            id = INCOME_GIFT,
            name = "红包",
            type = EntryType.INCOME,
            glyph = "红",
            color = MineralPalette.CINNABAR,
            order = 4,
            keywords = """
                红包 收红包 抢红包 压岁钱 礼金 生日红包 收礼 微信红包 红包收入 亲友红包
                收压岁钱
            """.trimIndent(),
        ),
        category(
            id = INCOME_OTHER,
            name = "其他收入",
            type = EntryType.INCOME,
            glyph = "杂",
            color = MineralPalette.INK_GRAY,
            order = 5,
            keywords = """
                其他收入 报销 退款 退钱 返现 返利 卖二手 卖东西 出了闲置 闲置 闲鱼 中奖
                补贴 还我 还给我 收款 二手 卖了 卖出 卖掉 转卖 出售 赔偿 保险理赔 退费
            """.trimIndent(),
        ),
    )

    val BY_ID = DEFAULT_CATEGORIES.associateBy { it.id }
    val DEFAULT_IDS: Set<String> = BY_ID.keys

    /** Name-based lexicon used when a user recreates a category with a familiar built-in name. */
    val LEXICON_BY_NAME: Map<String, List<String>> = DEFAULT_CATEGORIES.associate { it.name to it.keywords }

    private fun category(
        id: String,
        name: String,
        type: EntryType,
        glyph: String,
        color: Long,
        order: Int,
        keywords: String,
    ): Category = Category(
        id = id,
        name = name,
        type = type,
        glyph = glyph,
        color = color,
        keywords = parseKeywords(keywords),
        isBuiltIn = true,
        sortOrder = order,
    )

    fun parseKeywords(raw: String): List<String> = raw
        .split(Regex("[\\s,，、;；]+"))
        .map { normalizeKeyword(it) }
        .filter { it.isNotEmpty() }
        .distinct()

    fun normalizeKeyword(raw: String): String = raw.trim().lowercase()
        .replace("（", "(")
        .replace("）", ")")
}
