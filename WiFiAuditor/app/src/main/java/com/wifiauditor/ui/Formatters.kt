package com.wifiauditor.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ptBr: Locale = Locale.forLanguageTag("pt-BR")

fun formatDateTime(millis: Long): String = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", ptBr).format(Date(millis))

fun formatTime(millis: Long): String = SimpleDateFormat("HH:mm:ss", ptBr).format(Date(millis))
