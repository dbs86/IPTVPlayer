package com.david.iptvplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import com.david.iptvplayer.ui.theme.LocalAppearance
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TvTile(modifier:Modifier=Modifier,selected:Boolean=false,onFocus:()->Unit={},onClick:()->Unit,content:@Composable BoxScope.(Boolean)->Unit) {
    var focused by remember { mutableStateOf(false) }
    val c=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(LocalAppearance.current.corners.dp)
    Box(modifier.onFocusChanged { focused=it.isFocused; if(it.isFocused) onFocus() }
        .onPreviewKeyEvent {
            if(it.key==Key.DirectionCenter || it.key==Key.Enter || it.key==Key.NumPadEnter) {
                if(it.type==KeyEventType.KeyUp) onClick(); true
            } else false
        }
        .focusable()
        .scale(if(focused) 1.025f else 1f)
        .clip(shape).background(if(focused || selected) c.surfaceVariant else c.surface)
        .border(if(focused) 3.dp else 1.dp,if(focused) lerp(c.primary,Color.White,.37f) else if(selected) c.primary else c.outline,shape),
        contentAlignment=Alignment.CenterStart) { content(focused) }
}
@Composable
fun Pill(text:String,selected:Boolean=false,modifier:Modifier=Modifier,onFocus:()->Unit={},onClick:()->Unit) {
    TvTile(modifier,selected,onFocus,onClick) {
        Text(text,Modifier.padding(horizontal=13.dp,vertical=8.dp),fontSize=13.sp,fontWeight=if(selected) FontWeight.Bold else FontWeight.Medium,
            color=if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
    }
}
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchBox(label:String,value:String,onValue:(String)->Unit,modifier:Modifier=Modifier,onSearch:()->Unit={}) {
    var editing by remember { mutableStateOf(false) }
    var finishAction by remember { mutableStateOf(0) }
    val button=remember { FocusRequester() };val field=remember { FocusRequester() }
    val keyboard=LocalSoftwareKeyboardController.current
    val focus=LocalFocusManager.current
    fun finish(search:Boolean=false) { keyboard?.hide();finishAction=if(search)2 else 1;editing=false }
    BackHandler(editing) { finish() }
    LaunchedEffect(editing) {
        if(editing) { field.requestFocus();keyboard?.show() }
        else if(finishAction!=0) {
            val action=finishAction;finishAction=0
            runCatching { button.requestFocus() }
            if(action==2) onSearch() else if(action==3) focus.moveFocus(FocusDirection.Up) else if(action==4) focus.moveFocus(FocusDirection.Down)
        }
    }
    Box(modifier.height(52.dp)) {
        TvTile(Modifier.fillMaxSize().focusRequester(button).focusProperties { canFocus=!editing }.alpha(if(editing)0f else 1f),onClick={editing=true}) {
            Text(if(value.isBlank()) "⌕  $label" else "⌕  $value",Modifier.padding(horizontal=12.dp),maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=13.sp)
        }
        OutlinedTextField(value,onValue,Modifier.fillMaxSize().alpha(if(editing)1f else 0f).focusRequester(field).focusProperties { canFocus=editing }
            .onPreviewKeyEvent { if(editing && (it.key==Key.DirectionUp || it.key==Key.DirectionDown)) { if(it.type==KeyEventType.KeyUp) { keyboard?.hide();finishAction=if(it.key==Key.DirectionUp)3 else 4;editing=false };true } else false },
            singleLine=true,placeholder={Text(label,fontSize=12.sp)},textStyle=MaterialTheme.typography.bodySmall,
            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),keyboardActions=KeyboardActions(onSearch={finish(true)}),
            enabled=editing)
    }
}
@Composable
fun Artwork(url:String,title:String,modifier:Modifier=Modifier,fit:Boolean=false) {
    var loaded by remember(url) { mutableStateOf(false) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center) {
        if(!loaded) Text(title.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.uppercase() }.joinToString(""),fontWeight=FontWeight.Bold,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=20.sp)
        if(url.isNotBlank()) AsyncImage(model=url,onSuccess={loaded=true},contentDescription=title,modifier=Modifier.fillMaxSize(),contentScale=if(fit) ContentScale.Fit else ContentScale.Crop)
    }
}
@Composable
fun EmptyPanel(message:String,modifier:Modifier=Modifier) {
    Box(modifier.fillMaxSize(),contentAlignment=Alignment.Center) { Text(message,color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=15.sp) }
}
fun clockTime(seconds:Long):String=SimpleDateFormat("HH:mm",Locale.getDefault()).format(Date(seconds*1000))
@Composable
fun rememberNow():Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()/1000) }
    LaunchedEffect(Unit) { while(true) { kotlinx.coroutines.delay(15000);now=System.currentTimeMillis()/1000 } }
    return now
}
