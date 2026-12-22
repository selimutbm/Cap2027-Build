package org.example.focus

import androidx.compose.ui.graphics.graphicsLayer
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import zen.*

private val rowHeight=52.dp

// Use the very same row for emphasis, conversions and the synchronous Done tap.
// The first visible row alone is ambiguous with a partially scrolled item.
private fun LazyListState.selection(count:Int):Int {
    val h=layoutInfo.visibleItemsInfo.firstOrNull()?.size?:Int.MAX_VALUE
    return (firstVisibleItemIndex+if(firstVisibleItemScrollOffset>h/2)1 else 0).coerceIn(0,count-1)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun RowScope.Drum(state:LazyListState,count:Int,weight:Float,label:(Int)->String){
    val view=LocalView.current
    val jobs=rememberCoroutineScope()
    val index by remember(state,count){derivedStateOf {state.selection(count)}}
    LaunchedEffect(index){if(state.isScrollInProgress)view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)}
    LazyColumn(Modifier.weight(weight).fillMaxHeight(),state=state,
        horizontalAlignment=Alignment.CenterHorizontally,
        contentPadding=PaddingValues(vertical=rowHeight),
        flingBehavior=rememberSnapFlingBehavior(lazyListState=state)){
        items(count){ i->
            val chosen=i==index
            val emphasis by animateFloatAsState(if(chosen)1f else .84f,label="Selection")
            Box(Modifier.fillMaxWidth().height(rowHeight).clickable {
                jobs.launch {state.animateScrollToItem(i)}
            },contentAlignment=Alignment.Center){
                Text(uiWord(label(i)),modifier=Modifier.graphicsLayer{scaleX=emphasis;scaleY=emphasis},
                    fontSize=22.sp,maxLines=1,
                    fontWeight=if(chosen)FontWeight.Bold else FontWeight.Normal,
                    color=if(chosen)MaterialTheme.colorScheme.onSurface else
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.55f))
            }
        }
    }
}

@Composable internal fun DurationField(title:String,kind:DurationKind,seconds:Int?,modifier:Modifier=Modifier,required:Boolean=false,
                                      change:(Int?)->Unit){
    var open by rememberSaveable { mutableStateOf(false) }
    val palette=MaterialTheme.colorScheme
    val scale=kind.best(seconds?:0)
    val caption=if(seconds==null)"No limit" else if(seconds==0)"No wait" else
        (seconds/scale.seconds).toString()+" "+listOf("sec","min","h","d")[scale.ordinal]
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(palette.surfaceVariant.copy(alpha=.48f))
        .clickable {open=true}.padding(horizontal=14.dp,vertical=10.dp)){
        Text(title,fontSize=13.sp,color=palette.onSurfaceVariant)
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(uiWord(caption),Modifier.weight(1f),fontSize=17.sp,color=palette.primary,fontWeight=FontWeight.SemiBold)
            Text("›",color=palette.primary,fontSize=21.sp)
        }
    }
    if(!open)return
    val start=seconds?:if(kind==DurationKind.DAILY)1800 else 300
    val units=kind.scales
    val initial=kind.best(start)
    val unitState=rememberLazyListState(units.indexOf(initial))
    val unitIndex by remember(unitState){derivedStateOf {unitState.selection(units.size)}}
    val unit=units[unitIndex]
    val range=kind.range(unit)
    var amount by rememberSaveable { mutableIntStateOf(start/initial.seconds) }
    val number=key(unit){rememberLazyListState(amount.coerceIn(range)-range.first)}
    val current by remember(number,range){derivedStateOf {
        range.first+number.selection(range.last-range.first+1)
    }}
    LaunchedEffect(current,unit,unitState.isScrollInProgress){if(!unitState.isScrollInProgress)amount=current}
    AlertDialog(onDismissRequest={open=false},title={Text(title,fontWeight=FontWeight.SemiBold)},
        text={
            Column {
                Box(Modifier.fillMaxWidth().height(rowHeight*3)){
                    Box(Modifier.align(Alignment.Center).fillMaxWidth().height(rowHeight)
                        .background(palette.secondaryContainer.copy(alpha=.65f),RoundedCornerShape(15.dp)))
                    Row(Modifier.fillMaxSize()){
                        Drum(number,range.last-range.first+1,.43f){(range.first+it).toString()}
                        Drum(unitState,units.size,.57f){units[it].title}
                    }
                }
                if(kind.optional && !required)TextButton(onClick={change(null);open=false},modifier=Modifier.fillMaxWidth()){
                    Text(uiWord("No limit"))
                }
            }
        },confirmButton={Button(enabled=!unitState.isScrollInProgress && !number.isScrollInProgress,onClick={
            if(!unitState.isScrollInProgress && !number.isScrollInProgress){
                val selected=units[unitState.selection(units.size)]
                if(selected==unit){
                    val n=number.selection(range.last-range.first+1)+range.first
                    change(kind.convert(n,selected))
                    open=false
                }
            }
        }){Text(uiWord("Done"))}},dismissButton={TextButton(onClick={open=false}){Text(uiWord("Cancel"))}})
}
