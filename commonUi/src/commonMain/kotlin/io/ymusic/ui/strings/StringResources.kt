package io.ymusic.ui.strings

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.getPluralString as composeGetPluralString
import org.jetbrains.compose.resources.getString as composeGetString
import org.jetbrains.compose.resources.pluralStringResource as composePluralStringResource
import org.jetbrains.compose.resources.stringArrayResource as composeStringArrayResource
import org.jetbrains.compose.resources.stringResource as composeStringResource

/*
 * Upstream's sources read their strings through this package, from its own generated tables. Sonora's slots carry
 * Compose resources across modules, so here the same names stand for Compose's.
 */

typealias StringResource = org.jetbrains.compose.resources.StringResource

typealias PluralStringResource = org.jetbrains.compose.resources.PluralStringResource

typealias StringArrayResource = org.jetbrains.compose.resources.StringArrayResource

@Composable
fun stringResource(resource: StringResource): String = composeStringResource(resource)

@Composable
fun stringResource(resource: StringResource, vararg formatArgs: Any): String = composeStringResource(resource, *formatArgs)

@Composable
fun pluralStringResource(resource: PluralStringResource, quantity: Int): String = composePluralStringResource(resource, quantity)

@Composable
fun pluralStringResource(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    composePluralStringResource(resource, quantity, *formatArgs)

@Composable
fun stringArrayResource(resource: StringArrayResource): List<String> = composeStringArrayResource(resource)

suspend fun getString(resource: StringResource): String = composeGetString(resource)

suspend fun getString(resource: StringResource, vararg formatArgs: Any): String = composeGetString(resource, *formatArgs)

suspend fun getPluralString(resource: PluralStringResource, quantity: Int): String = composeGetPluralString(resource, quantity)

suspend fun getPluralString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    composeGetPluralString(resource, quantity, *formatArgs)
