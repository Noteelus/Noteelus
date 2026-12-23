// What the tests of several modules share. Desktop only: every test of the project runs there.
// It depends on no other module, so that the tests of the lowest module can use it
plugins {
    id("noteelus.kmp.library")
}
