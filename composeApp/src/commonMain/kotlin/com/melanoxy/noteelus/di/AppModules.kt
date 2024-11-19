package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.ui.components.navigation.Navigator
import com.melanoxy.noteelus.ui.components.navigation.NavigatorImpl
import com.melanoxy.noteelus.ui.components.screens.space.SpaceViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val viewModelModule = module {
    single<Navigator> { NavigatorImpl() }
    viewModel { SpaceViewModel() }
    //viewModel { EditorViewModel() }
}