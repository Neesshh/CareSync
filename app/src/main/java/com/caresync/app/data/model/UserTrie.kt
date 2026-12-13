package com.caresync.app.data.model


class UserTrie () {
    private val head = TrieNode(null)

    fun insert(user: UserProfile) {
        val key = (user.displayName.first + " " + user.displayName.last).uppercase().trim()
        var curr = this.head;
        for(i in key.indices) {
            var index = key[i].code - 'A'.code //converting char to index
            if(index !in 0..25) index = 26 //any non alpha values will be treated the same
            if(curr.children[index] == null) {
                curr.children[index] = TrieNode(curr)
            }
            curr = curr.children[index]!!;
        }
        //make sure the new profile is not a duplicate of an existing one by checking userId
        // O(n) should be fine cause who is gonna have more than 2-3 contacts with the same name
        for((user1) in curr.values)
        {
            if(user1.userId == user.user.userId) return
        }
        curr.values.add(user)
    }

    fun insert(users: Iterable<UserProfile>) {
        for(user in users) this.insert(user)
    }


    fun find(name: String): List<UserProfile> {
        val key = name.uppercase().trim()
        return this.head.find(key)
    }
}


/*
    may want to consider using recursive traversing so adding/removing one letter from search
    won't need to traverse the entire tree again
 */
class TrieNode(parent: TrieNode?) {
    val parent = parent
    val values = mutableListOf<UserProfile>()
    val children = arrayOfNulls<TrieNode>(size = 27) //room for each letter + space

    fun find(
        key: String,
        results: MutableList<UserProfile> = mutableListOf()
    ): MutableList<UserProfile> {

        if(key == "") { //if the key to find is empty, get data from all children
            results.addAll(this.values)
            for(c in children)
            {
                if(c != null) results.addAll(elements=c.find(key.drop(n=1)))
            }
        }
        else{ //otherwise continue normal search
            var index = key[0].code - 'A'.code
            if(index !in 0..25) index = 26
            if(this.children[index] != null)
            {
                results.addAll(this.children[index]!!.find(key.drop(n=1)))
            }
        }
        return results;
    }
}
