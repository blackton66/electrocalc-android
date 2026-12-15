package ru.electrocalc.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object ObjectsGraph
@Serializable data class ObjectDetail(val id: String) : NavRoute
@Serializable object AccountingGraph : NavRoute
@Serializable object SettingsGraph : NavRoute

interface NavRoute

object Tab {
    const val OBJECTS = "objects"
    const val ACCOUNTING = "accounting"
    const val SETTINGS = "settings"
}