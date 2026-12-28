package why.nully.cry.client.appkit.layout

internal data class PanelRect(val x:Float,val y:Float,val w:Float,val h:Float) {
 val right:Float get()=x+w
 val bottom:Float get()=y+h
 fun contains(px:Float,py:Float)=px>=x && px<right && py>=y && py<bottom
 fun intersects(r:PanelRect)=right>r.x && x<r.right && bottom>r.y && y<r.bottom
 fun inset(v:Float)=PanelRect(x+v,y+v,w-2f*v,h-2f*v)
}
