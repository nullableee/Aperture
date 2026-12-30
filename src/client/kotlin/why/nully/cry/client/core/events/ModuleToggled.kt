package why.nully.cry.client.core.events

/** Completed module lifecycle transition, independent of any UI consumer. */
data class ModuleToggled(val id:String,val name:String,val enabled:Boolean,val atNanos:Long)
