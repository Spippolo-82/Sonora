package io.ymusic.desktop.media

import kmpcommon.log.Logger
import java.awt.GraphicsEnvironment
import java.awt.MenuItem
import java.awt.Point
import java.awt.PopupMenu
import java.awt.event.ActionEvent
import java.awt.image.BufferedImage
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.SwingUtilities

/**
 * The tray icon as a StatusNotifierItem on the session bus — what KDE Plasma's tray (and GNOME's
 * AppIndicator extension) shows natively. The right-click menu is exported as `com.canonical.dbusmenu`
 * from [menu]'s items. Throws when no StatusNotifierWatcher is running, so the caller falls back to AWT.
 */
internal class LinuxStatusNotifierItem(
    private val title: String,
    icons: List<BufferedImage>,
    private val menu: PopupMenu?,
    private val onActivate: (Point) -> Unit,
    private val log: Logger,
) : Closeable {
    private val bus = DBusConnection.openSession()
    private val revision = AtomicInteger(1)
    private val pixmaps: List<List<Any>> = icons.map { image ->
        val argb = ByteArray(image.width * image.height * 4)
        var at = 0
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val pixel = image.getRGB(x, y)
                argb[at++] = (pixel ushr 24).toByte()
                argb[at++] = (pixel ushr 16).toByte()
                argb[at++] = (pixel ushr 8).toByte()
                argb[at++] = pixel.toByte()
            }
        }
        listOf(image.width, image.height, argb.asList())
    }

    init {
        try {
            val hasWatcher = bus.callBlocking(
                DBUS, DBUS_PATH, DBUS, "NameHasOwner", "s", listOf(WATCHER),
            ).body.single() as Boolean
            check(hasWatcher) { "no StatusNotifierWatcher on the session bus" }
            val name = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-${instances.incrementAndGet()}"
            val reply = bus.callBlocking(DBUS, DBUS_PATH, DBUS, "RequestName", "su", listOf(name, NAME_FLAG_DO_NOT_QUEUE))
                .body.single() as Long
            check(reply == NAME_PRIMARY_OWNER) { "bus name $name not granted ($reply)" }
            bus.startReceiving(::onMethodCall) { cause ->
                if (cause != null) log.log(Logger.Level.WARN, "tray bus connection lost", cause)
            }
            bus.callNoReply(WATCHER, WATCHER_PATH, WATCHER, "RegisterStatusNotifierItem", "s", listOf(name))
            log.log(Logger.Level.INFO, "tray published as StatusNotifierItem")
        } catch (error: Throwable) {
            bus.close()
            throw error
        }
    }

    override fun close() = bus.close()

    private fun onMethodCall(call: DBusMessage) {
        try {
            when (call.path) {
                ITEM_PATH -> item(call)
                MENU_PATH -> dbusMenu(call)
                else -> peerOr(call) {
                    bus.replyError(call, "org.freedesktop.DBus.Error.UnknownObject", "No such object ${call.path}")
                }
            }
        } catch (error: Throwable) {
            log.log(Logger.Level.WARN, "tray ${call.iface}.${call.member} failed", error)
            bus.replyError(call, "org.freedesktop.DBus.Error.Failed", error.message ?: error.javaClass.name)
        }
    }

    private inline fun peerOr(call: DBusMessage, otherwise: () -> Unit) = when (call.member) {
        "Ping" -> bus.reply(call)
        "GetMachineId" -> bus.reply(call, "s", listOf(File("/etc/machine-id").readText().trim()))
        else -> otherwise()
    }

    private fun item(call: DBusMessage) = when (call.member) {
        "Introspect" -> bus.reply(call, "s", listOf(ITEM_XML))
        "Get" -> property(call, itemProperties())
        "GetAll" -> bus.reply(call, "a{sv}", listOf(if (call.body.first() == ITEM_IFACE) itemProperties() else emptyMap()))
        "Activate", "SecondaryActivate" -> {
            val (x, y) = call.body
            val point = toUserSpace(x as Int, y as Int)
            SwingUtilities.invokeLater { onActivate(point) }
            bus.reply(call)
        }
        "ContextMenu", "Scroll" -> bus.reply(call)
        else -> peerOr(call) { unknownMethod(call) }
    }

    private fun itemProperties(): Map<String, Variant> = linkedMapOf(
        "Category" to Variant("s", "ApplicationStatus"),
        "Id" to Variant("s", "sonora"),
        "Title" to Variant("s", title),
        "Status" to Variant("s", "Active"),
        "WindowId" to Variant("i", 0),
        "IconName" to Variant("s", ""),
        "IconPixmap" to Variant("a(iiay)", pixmaps),
        "OverlayIconName" to Variant("s", ""),
        "OverlayIconPixmap" to Variant("a(iiay)", emptyList<Any>()),
        "AttentionIconName" to Variant("s", ""),
        "AttentionIconPixmap" to Variant("a(iiay)", emptyList<Any>()),
        "AttentionMovieName" to Variant("s", ""),
        "ToolTip" to Variant("(sa(iiay)ss)", listOf("", emptyList<Any>(), title, "")),
        "ItemIsMenu" to Variant("b", false),
        "Menu" to Variant("o", ObjectPath(if (menu != null) MENU_PATH else NO_MENU_PATH)),
    )

    private fun dbusMenu(call: DBusMessage) {
        when (call.member) {
            "Introspect" -> bus.reply(call, "s", listOf(MENU_XML))
            "Get" -> property(call, menuProperties())
            "GetAll" -> bus.reply(call, "a{sv}", listOf(if (call.body.first() == MENU_IFACE) menuProperties() else emptyMap()))
            "GetLayout" -> bus.reply(call, "u(ia{sv}av)", listOf(revision.get(), layout()))
            "GetGroupProperties" -> {
                @Suppress("UNCHECKED_CAST")
                val ids = call.body.first() as List<Int>
                val items = entries()
                val wanted = if (ids.isEmpty()) items.indices.map { it + 1 } else ids
                val rows = wanted.mapNotNull { id -> items.getOrNull(id - 1)?.let { listOf(id, entryProperties(it)) } }
                bus.reply(call, "a(ia{sv})", listOf(rows))
            }
            "GetProperty" -> {
                val (id, name) = call.body
                val value = entries().getOrNull(id as Int - 1)?.let(::entryProperties)?.get(name as String)
                if (value == null) {
                    bus.replyError(call, "org.freedesktop.DBus.Error.InvalidArgs", "No property $name on $id")
                } else {
                    bus.reply(call, "v", listOf(value))
                }
            }
            "Event" -> {
                val (id, eventId) = call.body
                if (eventId == "clicked") click(id as Int)
                bus.reply(call)
            }
            "EventGroup" -> {
                @Suppress("UNCHECKED_CAST")
                (call.body.first() as List<List<Any?>>).forEach { (id, eventId) -> if (eventId == "clicked") click(id as Int) }
                bus.reply(call, "ai", listOf(emptyList<Int>()))
            }
            // The labels follow the player state, so the host always fetches the layout afresh.
            "AboutToShow" -> {
                revision.incrementAndGet()
                bus.reply(call, "b", listOf(true))
            }
            "AboutToShowGroup" -> {
                revision.incrementAndGet()
                @Suppress("UNCHECKED_CAST")
                bus.reply(call, "aiai", listOf(call.body.first() as List<Int>, emptyList<Int>()))
            }
            else -> peerOr(call) { unknownMethod(call) }
        }
    }

    private fun menuProperties(): Map<String, Variant> = linkedMapOf(
        "Version" to Variant("u", 3L),
        "TextDirection" to Variant("s", "ltr"),
        "Status" to Variant("s", "normal"),
        "IconThemePath" to Variant("as", emptyList<String>()),
    )

    private fun entries(): List<MenuItem> = menu?.let { m -> (0 until m.itemCount).map(m::getItem) }.orEmpty()

    private fun entryProperties(item: MenuItem): Map<String, Variant> = if (item.label == SEPARATOR) {
        mapOf("type" to Variant("s", "separator"))
    } else {
        mapOf("label" to Variant("s", item.label.orEmpty().replace("_", "__")), "enabled" to Variant("b", item.isEnabled))
    }

    private fun layout(): List<Any> = listOf(
        0,
        mapOf("children-display" to Variant("s", "submenu")),
        entries().mapIndexed { index, item ->
            Variant("(ia{sv}av)", listOf(index + 1, entryProperties(item), emptyList<Variant>()))
        },
    )

    private fun click(id: Int) {
        val item = entries().getOrNull(id - 1)?.takeIf { it.isEnabled && it.label != SEPARATOR } ?: return
        SwingUtilities.invokeLater {
            val event = ActionEvent(item, ActionEvent.ACTION_PERFORMED, item.actionCommand)
            item.actionListeners.forEach { it.actionPerformed(event) }
        }
    }

    private fun property(call: DBusMessage, properties: Map<String, Variant>) {
        val value = properties[call.body.getOrNull(1) as String?]
        if (value == null) {
            bus.replyError(call, "org.freedesktop.DBus.Error.UnknownProperty", "No property ${call.body.getOrNull(1)}")
        } else {
            bus.reply(call, "v", listOf(value))
        }
    }

    private fun unknownMethod(call: DBusMessage) {
        bus.replyError(call, "org.freedesktop.DBus.Error.UnknownMethod", "No method ${call.iface}.${call.member}")
    }

    /** The host sends device pixels; AWT places windows in user space, scaled on HiDPI. */
    private fun toUserSpace(x: Int, y: Int): Point {
        val transform = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.defaultTransform
        return Point((x / transform.scaleX).toInt(), (y / transform.scaleY).toInt())
    }

    private companion object {
        val instances = AtomicInteger(0)
        const val DBUS = "org.freedesktop.DBus"
        const val DBUS_PATH = "/org/freedesktop/DBus"
        const val WATCHER = "org.kde.StatusNotifierWatcher"
        const val WATCHER_PATH = "/StatusNotifierWatcher"
        const val ITEM_PATH = "/StatusNotifierItem"
        const val ITEM_IFACE = "org.kde.StatusNotifierItem"
        const val MENU_PATH = "/MenuBar"
        const val MENU_IFACE = "com.canonical.dbusmenu"
        const val NO_MENU_PATH = "/NO_DBUSMENU"
        const val SEPARATOR = "-"
        const val NAME_FLAG_DO_NOT_QUEUE = 4L
        const val NAME_PRIMARY_OWNER = 1L

        val ITEM_XML = """
            |<!DOCTYPE node PUBLIC "-//freedesktop//DTD D-BUS Object Introspection 1.0//EN"
            | "http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd">
            |<node>
            |  <interface name="org.kde.StatusNotifierItem">
            |    <property name="Category" type="s" access="read"/>
            |    <property name="Id" type="s" access="read"/>
            |    <property name="Title" type="s" access="read"/>
            |    <property name="Status" type="s" access="read"/>
            |    <property name="WindowId" type="i" access="read"/>
            |    <property name="IconName" type="s" access="read"/>
            |    <property name="IconPixmap" type="a(iiay)" access="read"/>
            |    <property name="OverlayIconName" type="s" access="read"/>
            |    <property name="OverlayIconPixmap" type="a(iiay)" access="read"/>
            |    <property name="AttentionIconName" type="s" access="read"/>
            |    <property name="AttentionIconPixmap" type="a(iiay)" access="read"/>
            |    <property name="AttentionMovieName" type="s" access="read"/>
            |    <property name="ToolTip" type="(sa(iiay)ss)" access="read"/>
            |    <property name="ItemIsMenu" type="b" access="read"/>
            |    <property name="Menu" type="o" access="read"/>
            |    <method name="ContextMenu"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
            |    <method name="Activate"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
            |    <method name="SecondaryActivate"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
            |    <method name="Scroll"><arg name="delta" type="i" direction="in"/><arg name="orientation" type="s" direction="in"/></method>
            |    <signal name="NewTitle"/>
            |    <signal name="NewIcon"/>
            |    <signal name="NewToolTip"/>
            |    <signal name="NewStatus"><arg name="status" type="s"/></signal>
            |  </interface>
            |  <interface name="org.freedesktop.DBus.Properties">
            |    <method name="Get"><arg type="s" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="out"/></method>
            |    <method name="GetAll"><arg type="s" direction="in"/><arg type="a{sv}" direction="out"/></method>
            |  </interface>
            |</node>
        """.trimMargin()

        val MENU_XML = """
            |<!DOCTYPE node PUBLIC "-//freedesktop//DTD D-BUS Object Introspection 1.0//EN"
            | "http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd">
            |<node>
            |  <interface name="com.canonical.dbusmenu">
            |    <property name="Version" type="u" access="read"/>
            |    <property name="TextDirection" type="s" access="read"/>
            |    <property name="Status" type="s" access="read"/>
            |    <property name="IconThemePath" type="as" access="read"/>
            |    <method name="GetLayout">
            |      <arg type="i" name="parentId" direction="in"/>
            |      <arg type="i" name="recursionDepth" direction="in"/>
            |      <arg type="as" name="propertyNames" direction="in"/>
            |      <arg type="u" name="revision" direction="out"/>
            |      <arg type="(ia{sv}av)" name="layout" direction="out"/>
            |    </method>
            |    <method name="GetGroupProperties">
            |      <arg type="ai" name="ids" direction="in"/>
            |      <arg type="as" name="propertyNames" direction="in"/>
            |      <arg type="a(ia{sv})" name="properties" direction="out"/>
            |    </method>
            |    <method name="GetProperty">
            |      <arg type="i" name="id" direction="in"/>
            |      <arg type="s" name="name" direction="in"/>
            |      <arg type="v" name="value" direction="out"/>
            |    </method>
            |    <method name="Event">
            |      <arg type="i" name="id" direction="in"/>
            |      <arg type="s" name="eventId" direction="in"/>
            |      <arg type="v" name="data" direction="in"/>
            |      <arg type="u" name="timestamp" direction="in"/>
            |    </method>
            |    <method name="EventGroup">
            |      <arg type="a(isvu)" name="events" direction="in"/>
            |      <arg type="ai" name="idErrors" direction="out"/>
            |    </method>
            |    <method name="AboutToShow">
            |      <arg type="i" name="id" direction="in"/>
            |      <arg type="b" name="needUpdate" direction="out"/>
            |    </method>
            |    <method name="AboutToShowGroup">
            |      <arg type="ai" name="ids" direction="in"/>
            |      <arg type="ai" name="updatesNeeded" direction="out"/>
            |      <arg type="ai" name="idErrors" direction="out"/>
            |    </method>
            |    <signal name="ItemsPropertiesUpdated">
            |      <arg type="a(ia{sv})" name="updatedProps"/>
            |      <arg type="a(ias)" name="removedProps"/>
            |    </signal>
            |    <signal name="LayoutUpdated">
            |      <arg type="u" name="revision"/>
            |      <arg type="i" name="parent"/>
            |    </signal>
            |  </interface>
            |  <interface name="org.freedesktop.DBus.Properties">
            |    <method name="Get"><arg type="s" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="out"/></method>
            |    <method name="GetAll"><arg type="s" direction="in"/><arg type="a{sv}" direction="out"/></method>
            |  </interface>
            |</node>
        """.trimMargin()
    }
}
