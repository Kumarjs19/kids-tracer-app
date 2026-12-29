package com.example.kidstracer.ui

/** "1 day", "2 days". */
fun counted(n: Int, one: String, many: String = one + "s"): String = "$n ${if (n == 1) one else many}"
