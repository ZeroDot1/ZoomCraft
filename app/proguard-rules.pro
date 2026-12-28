# No reflection-based application APIs are used.
# Browser controls send enum names as part of the local HTTP protocol. Keep these
# names stable through R8 so release builds accept the same commands as debug builds.
-keepclassmembers enum org.zerodot1.zoomcraft.MagnifierEngine$Filter { *; }
