package com.caresync.app
import com.caresync.app.data.model.Name
import com.caresync.app.data.model.User
import com.caresync.app.data.model.UserProfile
import com.caresync.app.data.model.UserTrie
import org.junit.Test

class UserTrieUnitTest {
    @Test fun userTrie_InsertIntoEmpty() {
        val trie = UserTrie()
        val toAdd = UserProfile(
            user = User(name = Name(first = "Adam"))
        )
        trie.insert(toAdd)
        val result = trie.find("Adam")
        assert(result.size == 1 && result[0] == toAdd)
    }

    @Test fun userTrie_InsertMultipleIntoEmpty() {
        val trie = UserTrie()
        val john = UserProfile(User(name = Name(first = "John")))
        val adam = UserProfile(User(name = Name(first = "Adam")))
        val scott = UserProfile(User(name = Name(first = "Scott")))

        trie.insert(users = listOf(john, adam, scott))
        val result = trie.find("");
        assert(result.size == 3 && result == mutableListOf(adam, john, scott))
    }


    @Test fun userTrie_SearchEmpty_ReturnsAll() {
        val trie = UserTrie()
        val toAdd = UserProfile(
            user = User(name = Name(first = "Adam"))
        )
        trie.insert(toAdd)
        val result = trie.find("")
        assert(result.size == 1 && result[0] == toAdd)
    }

    @Test fun userTrie_PartialSearch_ReturnsAllMatching() {
        val trie = UserTrie()
        val adam = UserProfile(
            user = User(name = Name(first = "Adam"))
        )

        val adamas = UserProfile(
            user = User(name = Name(first = "Adamas"))
        )

        val john = UserProfile(
            user = User(name = Name(first = "John"))
        )

        trie.insert(listOf(adam, adamas, john))

        val result = trie.find("Adam")
        assert(result.size == 2 && result == mutableListOf(adam, adamas))
    }

    @Test fun userTrie_SearchNameWithSpace() {
        val trie = UserTrie()
        val john1 = UserProfile(user = User(name = Name(first = "John", last = "Smith")))
        val john2 = UserProfile(user = User(name = Name(first = "John", last = "Cena")))
        val adam = UserProfile(user = User(name = Name(first = "Adam", last = "Smith")))
        trie.insert(listOf(john1, john2, adam))

        val result = trie.find(name = "John Smith")
        assert(result.size == 1 && result == mutableListOf(john1))
    }

    @Test fun userTrie_SearchWithInvalidCharacters() {
        val trie = UserTrie()
        val john1 = UserProfile(user = User(name = Name(first = "John", last = "Smith")))
        val john2 = UserProfile(user = User(name = Name(first = "John", last = "Cena")))
        val adam = UserProfile(user = User(name = Name(first = "Adam", last = "Smith")))
        trie.insert(listOf(john1, john2, adam))

        //should give me back both Johns
        val result = trie.find(name = "John.")
        assert(result.size == 2 && result == mutableListOf(john2, john1))
    }

    @Test fun userTrie_InsertingSameName_AddsBoth() {
        val trie = UserTrie()
        val john1 = UserProfile(user = User(
            userId = "1",
            name = Name(first = "John", last = "Smith")
        ))
        val john2 = UserProfile(user = User(
            userId = "2",
            name = Name(first = "John", last = "Smith")
        ))
        val adam = UserProfile(user = User(name = Name(first = "Adam")))
        trie.insert(listOf(john1, john2, adam))

        val result = trie.find("John Smith")
        assert(result.size == 2 && result == mutableListOf(john1, john2))
    }

    @Test fun userTrie_InsertingDuplicateUser_IgnoresDuplicate() {
        val trie = UserTrie()
        val john1 = UserProfile(user = User(
            userId = "1",
            name = Name(first = "John", last = "Smith")
        ))
        val adam = UserProfile(user = User(name = Name(first = "Adam")))
        trie.insert(listOf(john1, john1, adam))

        val result = trie.find("John Smith")
        assert(result.size == 1 && result == mutableListOf(john1))
    }

}