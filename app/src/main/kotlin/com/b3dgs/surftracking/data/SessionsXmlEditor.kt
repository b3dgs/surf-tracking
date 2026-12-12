/*
 * Copyright (C) 2018-2026 Byron 3D Games Studio (www.b3dgs.com) Pierre-Alexandre (contact@b3dgs.com)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.b3dgs.surftracking.data

import java.io.IOException
import java.time.LocalDate

/**
 * Changes the sessions declared in the sessions file by editing its text in place: comments, layout, unknown
 * attributes and the way untouched values are written are kept as they are, since the file may be maintained by hand.
 *
 * A session is designated by its day and its position among the sessions declared that day (starting at 1), which
 * is what binds it to its folder. Each change is checked before it is returned: read again, the new text must hold
 * the same sessions as before, but the one that was changed.
 */
object SessionsXmlEditor {
    private const val EMPTY = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<sessions>\n</sessions>\n"

    /**
     * Set the stats of a session. If fewer sessions than [slot] are declared that day, the session is added after
     * them, preceded by as many sessions without stats as needed for it to take that position.
     *
     * @param text content of the sessions file, `null` if there is none yet.
     * @return the new content of the sessions file.
     */
    @Throws(IOException::class)
    fun save(text: String?, date: LocalDate, slot: Int, stats: SessionStats): String {
        require(slot >= 1) { "Invalid session position: $slot" }
        val source = text?.takeUnless(String::isBlank) ?: EMPTY
        val document = Document(source)
        val declared = document.sessions(date)
        val wanted = SessionAttributes.write(stats)
        return if (slot <= declared.size) {
            document.apply(document.update(declared[slot - 1], wanted)).verified(source, date) { before, after ->
                after.size == before.size && after.indices.all { index ->
                    if (index == slot - 1) {
                        SessionAttributes.write(after[index]) == wanted
                    } else {
                        after[index] == before[index]
                    }
                }
            }
        } else {
            document.apply(document.insert(date, declared, slot, wanted)).verified(source, date) { before, after ->
                after.size == slot && after.take(before.size) == before &&
                    after.subList(before.size, slot - 1).all { it == SessionStats() } &&
                    SessionAttributes.write(after.last()) == wanted
            }
        }
    }

    /**
     * Remove a declared session.
     *
     * @param keepSlot leave a session without stats in its place, so that the next sessions of the day keep their
     * position, and with it their folder.
     * @return the new content of the sessions file.
     */
    @Throws(IOException::class)
    fun delete(text: String, date: LocalDate, slot: Int, keepSlot: Boolean): String {
        val document = Document(text)
        val session = document.sessions(date).getOrNull(slot - 1) ?: throw IOException("No session $slot on $date")
        return document.apply(document.delete(session, keepSlot)).verified(text, date) { before, after ->
            if (keepSlot) {
                after.size == before.size &&
                    after.indices.all { after[it] == if (it == slot - 1) SessionStats() else before[it] }
            } else {
                after == before.filterIndexed { index, _ -> index != slot - 1 }
            }
        }
    }

    /** Refuse a change that would alter anything but the sessions of the day it is about. */
    private fun String.verified(
        source: String,
        date: LocalDate,
        sameDay: (before: List<SessionStats>, after: List<SessionStats>) -> Boolean,
    ): String {
        fun XmlSession.sameDay() = year == date.year && month == date.monthValue && day == date.dayOfMonth
        val before = SessionsXmlParser.parse(source)
        val after = SessionsXmlParser.parse(this)
        val others = before.filterNot { it.sameDay() } == after.filterNot { it.sameDay() }
        fun List<XmlSession>.ofDay() = filter { it.sameDay() }.map { it.stats }
        if (!others || !sameDay(before.ofDay(), after.ofDay())) {
            throw IOException("Change of the sessions file refused: it would alter other sessions")
        }
        return this
    }
}

private class Attribute(val name: String, val value: String, val start: Int, val valueStart: Int, val valueEnd: Int) {
    /** After the closing quote. */
    val end: Int get() = valueEnd + 1
}

private class Node(val name: String, val start: Int, val parent: Node?) {
    val attributes = ArrayList<Attribute>()
    val children = ArrayList<Node>()
    var selfClosing = false

    /** After the opening tag. */
    var openEnd = 0

    /** Where the closing tag starts, for an element that is not self closing. */
    var closeStart = 0

    /** After the whole element. */
    var end = 0

    val year: Int? get() = name.filter(Char::isDigit).toIntOrNull()

    /** Month and day as one number, such as 714 for July 14th, if the element is a dated session. */
    val monthDay: Int?
        get() {
            val date = attribute(SessionAttributes.DATE)?.value?.split('-') ?: return null
            val month = date.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
            val day = date.getOrNull(1)?.trim()?.toIntOrNull() ?: return null
            return month * 100 + day
        }

    fun attribute(name: String): Attribute? = attributes.firstOrNull { it.name == name }
}

private class Edit(val start: Int, val end: Int, val text: String)

/** Just enough of an XML reader to know where elements and attributes are in the text. */
private class Document(private val source: String) {
    private val root: Node = read()
    private val newline = if (source.contains("\r\n")) "\r\n" else "\n"

    /** Sessions declared on a day, in file order: same reading as [SessionsXmlParser]. */
    fun sessions(date: LocalDate): List<Node> {
        val monthDay = date.monthValue * 100 + date.dayOfMonth
        return root.children.filter { it.year == date.year }.flatMap { year ->
            year.children.filter { it.monthDay == monthDay }
        }
    }

    fun apply(edits: List<Edit>): String {
        val text = StringBuilder(source)
        // From the end, so that positions stay valid; at the same position, removals before additions.
        edits.sortedWith(compareByDescending<Edit> { it.start }.thenByDescending { it.end }).forEach {
            text.replace(it.start, it.end, it.text)
        }
        return text.toString()
    }

    /** Only the attributes whose value changes are rewritten, added after the one they follow, or removed. */
    fun update(session: Node, wanted: Map<String, String>): List<Edit> {
        val current = SessionAttributes.write(SessionAttributes.read { session.attribute(it)?.value.orEmpty() })
        val quote = session.attribute(SessionAttributes.DATE)?.let { source[it.valueStart - 1] } ?: '"'
        val edits = ArrayList<Edit>()
        val added = LinkedHashMap<Int, StringBuilder>()
        var anchor = session.attribute(SessionAttributes.DATE)?.end ?: (session.start + 1 + session.name.length)
        for (name in SessionAttributes.STATS) {
            val attribute = session.attribute(name)
            val value = wanted[name]
            when {
                value == current[name] -> attribute?.let { anchor = it.end }
                value == null -> attribute?.let { removed ->
                    var start = removed.start
                    while (source[start - 1].isWhitespace()) start--
                    edits += Edit(start, removed.end, "")
                }

                attribute != null -> {
                    edits += Edit(attribute.valueStart, attribute.valueEnd, escape(value))
                    anchor = attribute.end
                }

                else -> added.getOrPut(anchor) { StringBuilder() }.append(" $name=$quote${escape(value)}$quote")
            }
        }
        added.forEach { (position, text) -> edits += Edit(position, position, text.toString()) }
        return edits
    }

    /** The session goes after the last one declared up to its day, in the element of its year. */
    fun insert(date: LocalDate, declared: List<Node>, slot: Int, wanted: Map<String, String>): List<Edit> {
        val name = declared.lastOrNull()?.name
            ?: root.children.firstNotNullOfOrNull { year -> year.children.firstOrNull { it.monthDay != null }?.name }
            ?: "session"
        val day = "%02d-%02d".format(date.monthValue, date.dayOfMonth)
        val placeholders = List(slot - 1 - declared.size) { "<$name ${SessionAttributes.DATE}=\"$day\"/>" }
        val stats = wanted.entries.joinToString("") { " ${it.key}=\"${escape(it.value)}\"" }
        val elements = placeholders + "<$name ${SessionAttributes.DATE}=\"$day\"$stats/>"

        val year = declared.lastOrNull()?.parent ?: root.children.lastOrNull { it.year == date.year }
            ?: return listOf(insertYear(date.year, elements))
        val monthDay = date.monthValue * 100 + date.dayOfMonth
        val dated = year.children.filter { it.monthDay != null }
        val previous = dated.lastOrNull { it.monthDay!! <= monthDay }
        val next = dated.firstOrNull()
        return listOf(
            when {
                previous != null -> {
                    val indent = indentOf(previous) ?: childIndent(year)
                    Edit(previous.end, previous.end, elements.joinToString("") { newline + indent + it })
                }

                next != null -> {
                    val indent = indentOf(next) ?: childIndent(year)
                    Edit(next.start, next.start, elements.joinToString("") { it + newline + indent })
                }

                else -> inside(year, elements, childIndent(year))
            },
        )
    }

    fun delete(session: Node, keepSlot: Boolean): List<Edit> {
        if (keepSlot) {
            val date = session.attribute(SessionAttributes.DATE)!!
            val placeholder = "<${session.name} ${source.substring(date.start, date.end)}/>"
            return listOf(Edit(session.start, session.end, placeholder))
        }
        // The whole line goes with the session when it is alone on it.
        var start = session.start
        while (start > 0 && source[start - 1].isBlank()) start--
        var end = session.end
        while (end < source.length && source[end].isBlank()) end++
        val ownLine = (start == 0 || source[start - 1] == '\n') && (end == source.length || source[end] in "\r\n")
        if (!ownLine) return listOf(Edit(session.start, session.end, ""))
        if (source.startsWith("\r\n", end)) end += 2 else if (end < source.length) end++
        return listOf(Edit(start, end, ""))
    }

    /** Years follow the order they already have in the file, oldest first unless told otherwise. */
    private fun insertYear(year: Int, elements: List<String>): Edit {
        val years = root.children.filter { it.year != null }
        val yearIndent = years.firstNotNullOfOrNull(::indentOf) ?: childIndent(root)
        val sessionIndent = years.firstNotNullOfOrNull { it.children.firstNotNullOfOrNull(::indentOf) }
            ?: (yearIndent + unit())
        val content = elements.joinToString("") { newline + sessionIndent + it }
        val block = "<_$year>$content$newline$yearIndent</_$year>"
        val descending = years.size >= 2 && years.first().year!! > years.last().year!!
        val previous = years.lastOrNull { if (descending) it.year!! > year else it.year!! < year }
        return when {
            previous != null -> Edit(previous.end, previous.end, newline + yearIndent + block)
            years.isNotEmpty() -> Edit(years.first().start, years.first().start, block + newline + yearIndent)
            else -> inside(root, listOf(block), yearIndent)
        }
    }

    /** First content of an element, which gets a closing tag if it had none. */
    private fun inside(node: Node, elements: List<String>, indent: String): Edit {
        val content = elements.joinToString("") { newline + indent + it }
        val closing = newline + indentOf(node).orEmpty()
        if (node.selfClosing) {
            var start = node.openEnd - 2
            while (source[start - 1].isWhitespace()) start--
            return Edit(start, node.openEnd, ">" + content + closing + "</${node.name}>")
        }
        val ownLine = source.substring(node.openEnd, node.closeStart).contains('\n')
        return Edit(node.openEnd, node.openEnd, if (ownLine) content else content + closing)
    }

    /** Spaces before an element which starts its line, `null` if it does not. */
    private fun indentOf(node: Node): String? {
        var start = node.start
        while (start > 0 && source[start - 1].isBlank()) start--
        return if (start == 0 || source[start - 1] == '\n') source.substring(start, node.start) else null
    }

    private fun childIndent(parent: Node): String =
        parent.children.firstNotNullOfOrNull(::indentOf) ?: (indentOf(parent).orEmpty() + unit())

    /** One level of indentation, as used between the root and the years. */
    private fun unit(): String {
        val outer = indentOf(root).orEmpty()
        val inner = root.children.firstNotNullOfOrNull(::indentOf)
        return inner?.takeIf { it.startsWith(outer) }?.removePrefix(outer)?.takeIf(String::isNotEmpty) ?: "  "
    }

    private fun Char.isBlank() = this == ' ' || this == '\t'

    private fun escape(value: String): String =
        value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;")

    private fun read(): Node {
        var root: Node? = null
        val open = ArrayList<Node>()
        var index = source.indexOf('<')
        while (index >= 0) {
            index = when {
                source.startsWith("<!--", index) -> after("-->", index + 4)
                source.startsWith("<![CDATA[", index) -> after("]]>", index + 9)
                source.startsWith("<?", index) -> after("?>", index + 2)
                source.startsWith("<!", index) -> after(">", index + 2)
                source.startsWith("</", index) -> {
                    val node = open.removeLastOrNull() ?: invalid("Unexpected closing tag", index)
                    node.closeStart = index
                    node.end = after(">", index + 2)
                    node.end
                }

                else -> {
                    val node = readTag(index, open.lastOrNull())
                    if (node.parent != null) node.parent.children += node else if (root == null) root = node
                    if (!node.selfClosing) open += node
                    node.openEnd
                }
            }
            index = source.indexOf('<', index)
        }
        if (open.isNotEmpty()) invalid("Missing closing tag", source.length)
        return root ?: invalid("No element", 0)
    }

    private fun readTag(start: Int, parent: Node?): Node {
        var index = start + 1
        while (index < source.length && !source[index].isWhitespace() && source[index] !in "/>") index++
        val node = Node(source.substring(start + 1, index), start, parent)
        while (true) {
            while (index < source.length && source[index].isWhitespace()) index++
            if (index >= source.length) invalid("Unfinished tag", start)
            if (source[index] == '>') {
                node.openEnd = index + 1
                break
            }
            if (source.startsWith("/>", index)) {
                node.selfClosing = true
                node.openEnd = index + 2
                break
            }
            val nameStart = index
            while (index < source.length && !source[index].isWhitespace() && source[index] != '=') index++
            val name = source.substring(nameStart, index)
            while (index < source.length && source[index].isWhitespace()) index++
            if (index >= source.length || source[index] != '=') invalid("Attribute without value", nameStart)
            index++
            while (index < source.length && source[index].isWhitespace()) index++
            val quote = source.getOrNull(index)?.takeIf { it == '"' || it == '\'' }
                ?: invalid("Value without quote", nameStart)
            val valueEnd = source.indexOf(quote, index + 1)
            if (valueEnd < 0) invalid("Unfinished value", nameStart)
            val value = unescape(source.substring(index + 1, valueEnd))
            node.attributes += Attribute(name, value, nameStart, index + 1, valueEnd)
            index = valueEnd + 1
        }
        node.end = node.openEnd
        return node
    }

    private fun unescape(value: String): String = ENTITY.replace(value) { match ->
        val entity = match.groupValues[1]
        when {
            entity == "amp" -> "&"
            entity == "lt" -> "<"
            entity == "gt" -> ">"
            entity == "quot" -> "\""
            entity == "apos" -> "'"
            entity.startsWith("#x") -> entity.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
            entity.startsWith("#") -> entity.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) }
            else -> null
        } ?: match.value
    }

    private fun after(marker: String, from: Int): Int {
        val index = source.indexOf(marker, from)
        return if (index < 0) invalid("Missing $marker", from) else index + marker.length
    }

    private fun invalid(message: String, position: Int): Nothing =
        throw InvalidSessionsFileException(IllegalArgumentException("$message at $position"))

    private companion object {
        val ENTITY = Regex("&(#?[A-Za-z0-9]+);")
    }
}
