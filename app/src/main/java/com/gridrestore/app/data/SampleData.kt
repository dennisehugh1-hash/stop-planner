package com.gridrestore.app.data

import com.gridrestore.app.domain.Stop
import com.gridrestore.app.domain.StopPriority

object SampleData {
    fun demoStops(): List<Stop> = listOf(
        Stop("1", "西湖印象城", "杭州市西湖区古墩路588号", 30.2901, 120.1001, priority = StopPriority.NORMAL),
        Stop("2", "城西银泰", "杭州市西湖区丰潭路380号", 30.2852, 120.1102, notes = "需先送达", priority = StopPriority.URGENT),
        Stop("3", "蓝钻天成", "杭州市拱墅区莫干山路969号", 30.3120, 120.1250, priority = StopPriority.NORMAL),
        Stop("4", "小河直街", "杭州市拱墅区小河路334号", 30.3280, 120.1360, priority = StopPriority.HIGHEST),
        Stop("5", "远洋乐堤港", "杭州市拱墅区大关路179号", 30.3185, 120.1480, priority = StopPriority.NORMAL),
    )
}
