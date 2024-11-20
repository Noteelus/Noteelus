package com.melanoxy.noteelus.di

import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.NoteeManagerImpl
import com.melanoxy.noteelus.ui.components.SharedComponentViewModel
import com.melanoxy.noteelus.ui.components.navigation.Navigator
import com.melanoxy.noteelus.ui.components.navigation.NavigatorImpl
import com.melanoxy.noteelus.ui.screens.editor.EditorViewModel
import com.melanoxy.noteelus.ui.screens.space.SpaceViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModules = module {
    single<Navigator> { NavigatorImpl() }
    single<NoteeManager> { NoteeManagerImpl() }
}

val viewModelModule = module {
    viewModel { SharedComponentViewModel() }
    viewModel { SpaceViewModel() }
    viewModel { EditorViewModel() }
}