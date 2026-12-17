package com.wifiauditor.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.wifiauditor.WiFiAuditorApp
import com.wifiauditor.feature.dashboard.DashboardViewModel
import com.wifiauditor.feature.lan.LanViewModel
import com.wifiauditor.feature.networks.NetworksViewModel
import com.wifiauditor.feature.report.ReportViewModel
import com.wifiauditor.feature.simulation.SimulationViewModel

object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { DashboardViewModel(repository()) }
        initializer { NetworksViewModel(repository()) }
        initializer { LanViewModel(repository()) }
        initializer { SimulationViewModel((this[APPLICATION_KEY] as WiFiAuditorApp), repository()) }
        initializer { ReportViewModel(repository()) }
    }
}

private fun CreationExtras.repository() = (this[APPLICATION_KEY] as WiFiAuditorApp).container.repository
