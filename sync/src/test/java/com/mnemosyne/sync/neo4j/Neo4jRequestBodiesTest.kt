package com.mnemosyne.sync.neo4j

import org.junit.Assert.assertEquals
import org.junit.Test

class Neo4jRequestBodiesTest {

    @Test
    fun `wraps statements and strips trailing semicolons`() {
        val body = Neo4jRequestBodies.build(
            listOf(
                "MERGE (n:User {id: 'u1'});",
                "MERGE (n:Entity {id: 'e1'})",
            ),
        )
        assertEquals(
            "{\"statements\":[" +
                "{\"statement\":\"MERGE (n:User {id: 'u1'})\"}," +
                "{\"statement\":\"MERGE (n:Entity {id: 'e1'})\"}" +
                "]}",
            body,
        )
    }

    @Test
    fun `escapes quotes backslashes and control characters`() {
        val body = Neo4jRequestBodies.build(listOf("SET n.name = 'a\\'s \"b\"\nline'"))
        assertEquals(
            "{\"statements\":[{\"statement\":\"SET n.name = 'a\\\\'s \\\"b\\\"\\nline'\"}]}",
            body,
        )
    }

    @Test
    fun `empty plan produces an empty statements array`() {
        assertEquals("{\"statements\":[]}", Neo4jRequestBodies.build(emptyList()))
    }

    @Test
    fun `buildSingle wraps one statement for the query API and strips the semicolon`() {
        assertEquals(
            "{\"statement\":\"MERGE (n:User {id: 'u1'})\"}",
            Neo4jRequestBodies.buildSingle("MERGE (n:User {id: 'u1'});"),
        )
    }
}
