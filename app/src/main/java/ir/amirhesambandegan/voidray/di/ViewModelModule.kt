package ir.amirhesambandegan.voidray.di

import ir.amirhesambandegan.voidray.data.viewModel.HomeViewModel
import ir.amirhesambandegan.voidray.data.viewModel.ProfilesViewModel
import ir.amirhesambandegan.voidray.data.viewModel.SettingsViewModel
import ir.amirhesambandegan.voidray.data.viewModel.StatisticsViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val viewModelModule = module {
    viewModelOf(::HomeViewModel)
    viewModelOf(::ProfilesViewModel)
    viewModelOf(::StatisticsViewModel)
    viewModelOf(::SettingsViewModel)
}
