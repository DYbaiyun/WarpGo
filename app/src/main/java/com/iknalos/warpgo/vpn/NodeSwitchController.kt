package com.iknalos.warpgo.vpn

/** Process-wide switcher so node lists can show the real current node. */
object NodeSwitchController {
    val switcher: NodeSwitcher by lazy { NodeSwitcher.default() }
}
