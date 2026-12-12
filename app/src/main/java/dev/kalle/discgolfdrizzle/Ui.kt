@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package dev.kalle.discgolfdrizzle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.*

internal val Ink = Color(0xFF0E1417)
private val Panel = Color(0xFF161F24)
private val Line = Color(0xFF26353F)
private val Quiet = Color(0xFF8EA9BC)
private val Paper = Color(0xFFF1F6FA)
internal val Accent = Color(0xFF5CB7F2)
private val Chance = Color(0xFFCBD5DE)
private val PointGreen = Color(0xFFB6F28A)
private val Blue = Color(0xFF4DA3E3)
private val Amber = Color(0xFFE6C47F)
private fun number(v: Double?, digits: Int = 1): String = v?.let { String.format(AppLanguage.locale,"%.${digits}f",it) } ?: "—"
private fun age(time: Long?, now: Long): String = time?.let { val m = ((now-it).coerceAtLeast(0)/60); if(m<60) (if (AppLanguage.swedish) "för ${m} min sedan" else "${m}m ago") else (if (AppLanguage.swedish) "för ${m/60} tim ${m%60} min sedan" else "${m/60}h ${m%60}m ago") } ?: uiText("no data", "data saknas")

@Composable
internal fun Glyph(kind: String, color: Color = Paper, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val s = size.width/24
        fun line(x: Float,y: Float,xx: Float,yy: Float) = drawLine(color,Offset(x*s,y*s),Offset(xx*s,yy*s),1.7f*s,androidx.compose.ui.graphics.StrokeCap.Round)
        when(kind) {
            "left" -> { line(14f,6f,8f,12f); line(8f,12f,14f,18f) }
            "right" -> { line(10f,6f,16f,12f); line(16f,12f,10f,18f) }
            "down" -> { line(6f,9f,12f,15f); line(12f,15f,18f,9f) }
            "up" -> { line(6f,15f,12f,9f); line(12f,9f,18f,15f) }
            "edit" -> { line(5f,17f,16f,6f); line(8f,20f,19f,9f); line(16f,6f,19f,9f); line(5f,17f,4f,21f); line(4f,21f,8f,20f); line(18f,4f,21f,7f) }
            "star" -> {
                val path=Path()
                for(i in 0..9) {
                    val a=-Math.PI/2+i*Math.PI/5; val radius=if(i%2==0) 10.0 else 4.5
                    val x=(12+radius*cos(a)).toFloat()*s; val y=(12+radius*sin(a)).toFloat()*s
                    if(i==0) path.moveTo(x,y) else path.lineTo(x,y)
                }
                path.close(); drawPath(path,color,style=Stroke(1.6f*s))
            }
            "pause" -> { line(8f,6f,8f,18f); line(16f,6f,16f,18f) }
            "play" -> drawPath(Path().apply { moveTo(8*s,5*s); lineTo(19*s,12*s); lineTo(8*s,19*s); close() },color)
            "now" -> { drawCircle(color,8*s,Offset(12*s,12*s),style=Stroke(1.6f*s)); drawCircle(color,2*s,Offset(12*s,12*s)); line(12f,1f,12f,5f); line(12f,19f,12f,23f) }
            "refresh" -> { drawArc(color,40f,280f,false,Offset(4*s,4*s),Size(16*s,16*s),style=Stroke(1.7f*s)); line(19f,3f,19f,9f); line(19f,9f,13f,9f) }
            "settings" -> { drawCircle(color,3*s,Offset(12*s,12*s),style=Stroke(1.6f*s)); drawCircle(color,8*s,Offset(12*s,12*s),style=Stroke(1.6f*s)); for(i in 0..7) { val a=i*Math.PI/4; line((12+8*cos(a)).toFloat(),(12+8*sin(a)).toFloat(),(12+10*cos(a)).toFloat(),(12+10*sin(a)).toFloat()) } }
            "wind" -> { line(2f,8f,17f,8f); line(2f,12f,22f,12f); line(2f,16f,14f,16f); drawArc(color,180f,180f,false,Offset(14*s,3*s),Size(6*s,5*s),style=Stroke(1.7f*s)) }
            "rain" -> { drawPath(Path().apply { moveTo(12*s,2*s); cubicTo(8*s,9*s,5*s,12*s,5*s,15*s); cubicTo(5*s,24*s,19*s,24*s,19*s,15*s); cubicTo(19*s,12*s,16*s,9*s,12*s,2*s); close() },color,style=Stroke(1.7f*s)) }
            "chart" -> { line(3f,20f,3f,13f); line(9f,20f,9f,7f); line(15f,20f,15f,11f); line(21f,20f,21f,3f) }
            "clock" -> { drawCircle(color,9*s,Offset(12*s,12*s),style=Stroke(1.6f*s)); line(12f,6f,12f,12f); line(12f,12f,16f,14f) }
            "calendar" -> { drawRoundRect(color,Offset(3*s,5*s),Size(18*s,16*s),androidx.compose.ui.geometry.CornerRadius(2*s),style=Stroke(1.6f*s)); line(3f,10f,21f,10f); line(8f,3f,8f,7f); line(16f,3f,16f,7f); drawCircle(color,1.3f*s,Offset(8*s,15*s)); drawCircle(color,1.3f*s,Offset(15*s,15*s)) }
            "radar" -> { drawCircle(color,9*s,Offset(12*s,12*s),style=Stroke(1.6f*s)); drawCircle(color,5*s,Offset(12*s,12*s),style=Stroke(1.2f*s)); line(12f,12f,19f,4f); drawCircle(color,1.4f*s,Offset(7*s,14*s)) }
            "history" -> { drawArc(color,-80f,310f,false,Offset(4*s,4*s),Size(16*s,16*s),style=Stroke(1.7f*s)); line(2f,5f,4f,11f); line(4f,11f,9f,8f); line(12f,7f,12f,12f); line(12f,12f,16f,14f) }
            else -> { drawCircle(color,9*s,Offset(12*s,12*s),style=Stroke(1.6f*s)); line(12f,11f,12f,17f); drawCircle(color,1*s,Offset(12*s,7*s)) }
        }
    }
}
@Composable private fun IconAction(kind: String, label: String, onClick: () -> Unit, color: Color = Paper) {
    IconButton(onClick=onClick,modifier=Modifier.size(48.dp).semantics { contentDescription=label }) { Glyph(kind,color) }
}
@Composable private fun Eyebrow(text: String, color: Color = Quiet) { Text(text.uppercase(),color=color,fontSize=10.sp,letterSpacing=1.6.sp,fontWeight=FontWeight.Medium) }

@Composable
fun DrizzleApp(model: DrizzleViewModel) {
    val s by model.state.collectAsStateWithLifecycle()
    val locations by model.locations.collectAsStateWithLifecycle()
    var locationMenu by remember {mutableStateOf(false)}
    var returnToSettings by remember { mutableStateOf(false) }
    val settingsScroll = rememberScrollState()
    var appOptions by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<String?>(null) }
    val context=LocalContext.current
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {grants ->
        if(grants.values.any {it}) model.useCurrentLocation() else model.locationDenied(
            (context as? android.app.Activity)?.shouldShowRequestPermissionRationale(android.Manifest.permission.ACCESS_COARSE_LOCATION)==true)
    }
    val locationSettings=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if(hasLocationPermission(context) && context.getSystemService(android.location.LocationManager::class.java).isLocationEnabled)
            model.useCurrentLocation()
    }
    fun closeLocations(cancelled: Boolean = false) {
        locationMenu=false
        model.searchPlaces("")
        if (cancelled && returnToSettings) sheet="settings"
        returnToSettings=false
    }
    fun currentLocation() {
        closeLocations()
        if(hasLocationPermission(context)) model.useCurrentLocation()
        else permission.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION))
    }
    fun recoverLocation() {
        when(locations.locationError) {
            LocationIssue.APP_PERMISSION -> locationSettings.launch(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")))
            LocationIssue.SERVICES -> locationSettings.launch(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            else -> if(hasLocationPermission(context)) model.useCurrentLocation()
                else permission.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION))
        }
    }
    var tab by rememberSaveableState("forecast")
    var scale by rememberSaveableState("hour")
    val scroll = rememberScrollState()
    val dayScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // Rows measure each cell in whole pixels. Canvas charts and scrolling must use
    // that same width or fractional-density rounding accumulates across the day.
    val cellPx = with(density) { 60.dp.roundToPx() }
    val cell = with(density) { cellPx.toDp() }
    val dailyCell = (100*density.fontScale.coerceAtLeast(1f)).dp
    var openedHour by remember { mutableLongStateOf(epoch()/3600*3600) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner,model) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                model.updateClock()
                openedHour=epoch()/3600*3600
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    // The timeline is navigation only. No planned round or saved start time.
    val today = Instant.ofEpochSecond(s.clock).atZone(weatherZone).toLocalDate()
    val first = today.atStartOfDay(weatherZone).toEpochSecond()
    // Keep one previous-hour column available even when reopening at midnight.
    val hourlyFirst = first-3600
    fun jump(time: Long) { scope.launch {
        if(scale=="day") dayScroll.animateScrollTo(0)
        else scroll.animateScrollTo(hourlyOpeningOffset(time,hourlyFirst,cellPx))
    } }
    LaunchedEffect(s.point.key, hourlyFirst, openedHour, s.forecast!=null) {
        if(s.forecast!=null) scroll.scrollTo(hourlyOpeningOffset(openedHour,hourlyFirst,cellPx))
    }
    MaterialTheme(colorScheme=darkColorScheme(primary=Accent,onPrimary=Ink,background=Ink,surface=Panel,onSurface=Paper,onSurfaceVariant=Quiet,outline=Line,secondary=Blue,secondaryContainer=Line,onSecondaryContainer=Accent)) {
        Scaffold(containerColor=Ink,bottomBar={
            Column(Modifier.background(Ink).navigationBarsPadding().padding(horizontal=16.dp,vertical=6.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Panel).padding(3.dp)) {
                        listOf("forecast" to uiText("Forecast", "Prognos"),"radar" to "Radar").forEach { (key,title) ->
                            val active = tab==key
                            Row(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(11.dp)).background(if(active) Line else Color.Transparent).clickable { tab=key },horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                                Glyph(if(key=="forecast") "chart" else "radar",if(active) Accent else Quiet)
                                Spacer(Modifier.width(7.dp)); Text(title,color=if(active) Paper else Quiet,fontSize=14.sp)
                            }
                        }
                    }
                    IconAction("now",uiText("Return to current weather", "Tillbaka till aktuellt väder"),{tab="forecast";jump(epoch())},Quiet)
                }
            }
        }) { insets ->
            WeatherPullToRefresh(s.refreshing, sheet==null && !locationMenu, {model.refreshSelected()},
                Modifier.fillMaxSize().padding(insets)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top=4.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).clickable {locationMenu=true}
                                .semantics {contentDescription=(if (AppLanguage.swedish) "${locations.book.displayName}. Välj plats" else "${locations.book.displayName}. Choose location")},verticalAlignment=Alignment.CenterVertically) {
                                Text(locations.book.displayName,fontSize=22.sp,fontWeight=FontWeight.SemiBold,maxLines=1,
                                    overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,modifier=Modifier.weight(1f,false))
                                Spacer(Modifier.width(5.dp)); Glyph("down",Quiet,Modifier.size(14.dp))
                            }
                            LocationMenu(locationMenu,locations,model,{ closeLocations() },::currentLocation,::recoverLocation,
                                onCancel={ closeLocations(cancelled = true) })
                        }
                        if(tab=="forecast") {
                            Text("V${today.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())}",
                                color=Quiet,fontSize=12.sp,modifier=Modifier.padding(end=10.dp))
                            Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Panel)) {
                                listOf("hour" to "clock","day" to "calendar").forEach { (value,icon) ->
                                    val color=if(scale==value) Accent else Quiet
                                    IconToggleButton(checked=scale==value,onCheckedChange={scale=value},
                                        modifier=Modifier.size(48.dp).semantics { contentDescription=if(value=="hour") uiText("Hourly forecast", "Timprognos") else uiText("Daily forecast", "Daglig prognos") },
                                        colors=IconButtonDefaults.iconToggleButtonColors(checkedContainerColor=Line,checkedContentColor=Accent,contentColor=Quiet)) {
                                        Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                            Glyph(icon,color,Modifier.size(19.dp))
                                            Text(if(value=="hour") uiText("Hour", "Timme") else uiText("Day", "Dag"),color=color,fontSize=10.sp,lineHeight=12.sp)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Panel)) { IconAction("settings",uiText("Settings", "Inställningar"),{sheet="settings"},Quiet) }
                    }
                    val fixOld=locations.book.selectedId==CURRENT_LOCATION && (locations.book.currentFixed?.let {s.clock-it>900} ?: true)
                    if(locations.locationError!=null) {
                        LocationRecovery(locations.locationError!!, ::recoverLocation)
                        TextButton(onClick={locationMenu=true},contentPadding=PaddingValues(0.dp)) { Text(uiText("Saved places", "Sparade platser"),fontSize=12.sp) }
                    } else if(locations.locating || fixOld) {
                        TextButton(onClick={locationMenu=true},contentPadding=PaddingValues(0.dp)) {
                            Text(if(locations.locating) uiText("Finding your location…", "Söker efter din plats…") else (if (AppLanguage.swedish) "Senaste position · ${locations.book.currentFixed?.let(::timeLabel) ?: "okänd"}" else "Last location fix · ${locations.book.currentFixed?.let(::timeLabel) ?: "unknown"}"),
                                color=if(locations.locationError!=null || fixOld) Amber else Quiet,fontSize=12.sp)
                        }
                    }
                    // Routine cache ages are details. Only a meaningful loss of data gets a notice.
                    if(s.forecast!=null && (s.forecastSource.error!=null || s.clock-s.forecast!!.fetched>10800)) {
                        TextButton(onClick={sheet="sources"},contentPadding=PaddingValues(0.dp)) { Text(uiText("Saved forecast", "Sparad prognos"),color=Amber,fontSize=13.sp) }
                    }
                    if(tab=="forecast") WeatherForecast(s,if(scale=="day") first else hourlyFirst,if(scale=="day") dayScroll else scroll,if(scale=="day") dailyCell else cell,scale=="day") else {
                        RadarPanel(s, locations.book.displayName) { sheet="evidence" }
                        NowcastStrip(s) { sheet="sources" }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        sheet?.let { current ->
            var detail by remember { mutableStateOf<String?>(null) }
            val goBack: () -> Unit = { detail = null }
            ModalBottomSheet(onDismissRequest={sheet=null},containerColor=Panel,
                sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=current=="settings")) {
                BackHandler(enabled=detail!=null, onBack=goBack)
                val page = detail ?: current
                val pageScroll = if (page=="settings") settingsScroll else rememberScrollState()
                Column(Modifier.fillMaxWidth().verticalScroll(pageScroll).padding(horizontal=if(current=="settings") 20.dp else 24.dp).padding(bottom=30.dp)) {
                    when(page) {
                        "settings" -> SettingsSheet(locations.book, appOptions, { appOptions = !appOptions }, {
                            returnToSettings=true; sheet=null; locationMenu=true
                        }) { detail=it }
                        "notifications" -> NotificationSettings(s,locations.book,goBack)
                        "changes" -> ChangesSheet(s,goBack)
                        "evidence" -> { SheetTitle(uiText("Rain evidence", "Regnunderlag")); Text(sourceText(s.motion.reason),color=Quiet); Spacer(Modifier.height(18.dp)); SourcesSheet(s,false) }
                        else -> SourcesSheet(s,onBack=if (detail!=null) goBack else null)
                    }
                }
            }
        }
    }
}

@Composable private fun rememberSaveableState(initial: String) = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initial) }
@Composable internal fun SettingsBack(onBack: () -> Unit) {
    IconAction("left",uiText("Back to settings", "Tillbaka till inställningar"),onBack,Accent)
}
@Composable private fun SheetTitle(title: String, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
        if (onBack!=null) SettingsBack(onBack)
        Text(title,fontSize=24.sp,fontWeight=FontWeight.Medium)
    }
}
@Composable private fun Detail(label: String,value: String) { Column(Modifier.padding(bottom=16.dp)) { Eyebrow(label); Text(value,modifier=Modifier.padding(top=5.dp),fontSize=14.sp) } }

private val TempHigh = Color(0xFF9FD5F5)
private val TempLow = Color(0xFF849FB3)
private fun DrawScope.chartText(text: String,x: Float,y: Float,color: Color=Quiet,sp: Float=13f) {
    drawContext.canvas.nativeCanvas.drawText(text,x,y,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color=android.graphics.Color.argb(255,(color.red*255).toInt(),(color.green*255).toInt(),(color.blue*255).toInt())
        textSize=sp.sp.toPx(); textAlign=android.graphics.Paint.Align.CENTER
        typeface=android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.NORMAL)
    })
}

private fun DrawScope.solarIcon(center: Offset, rise: Boolean, color: Color) {
    val unit=1.dp.toPx()
    fun line(x: Float,y: Float,xx: Float,yy: Float) = drawLine(color,
        center+Offset(x*unit,y*unit),center+Offset(xx*unit,yy*unit),1.3f*unit,
        androidx.compose.ui.graphics.StrokeCap.Round)
    line(-8f,3f,8f,3f)
    drawArc(color,180f,180f,false,center+Offset(-5*unit,-2*unit),Size(10*unit,10*unit),style=Stroke(1.3f*unit))
    line(-8f,-2f,-6f,-1f); line(6f,-1f,8f,-2f)
    line(-5f,-6f,-4f,-4f); line(4f,-4f,5f,-6f)
    line(0f,-11f,0f,-6f)
    val tip=if(rise) -11f else -6f
    val wing=if(rise) -9f else -8f
    line(-2f,wing,0f,tip); line(0f,tip,2f,wing)
}

private fun DrawScope.duskIcon(center: Offset, color: Color) {
    val u=1.dp.toPx()
    drawPath(Path().apply {
        moveTo(center.x+3*u,center.y-8*u)
        cubicTo(center.x-10*u,center.y-10*u,center.x-12*u,center.y+9*u,center.x+1*u,center.y+9*u)
        cubicTo(center.x+6*u,center.y+9*u,center.x+9*u,center.y+6*u,center.x+10*u,center.y+3*u)
        cubicTo(center.x+1*u,center.y+6*u,center.x-3*u,center.y-3*u,center.x+3*u,center.y-8*u)
        close()
    },color,style=Stroke(1.4f*u))
}

private fun DrawScope.columnHighlight(color: Color, x: Float, width: Float, height: Float = size.height) {
    drawRoundRect(color,Offset(x,0f),Size(width,height),
        androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
}

@Composable private fun ForecastPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(horizontal=8.dp,vertical=12.dp),content=content)
}

@Composable private fun WeatherForecast(s: ScreenState,first: Long,scroll: androidx.compose.foundation.ScrollState,cell: androidx.compose.ui.unit.Dp,daily: Boolean) {
    val forecast=s.forecast
    if(forecast==null) {
        Box(Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(22.dp)).background(Panel),contentAlignment=Alignment.Center) {
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                if(s.refreshing) CircularProgressIndicator(Modifier.size(26.dp),color=Accent,strokeWidth=2.dp)
                Spacer(Modifier.height(16.dp)); Text(if(s.refreshing) uiText("Loading forecast", "Hämtar prognos") else uiText("Forecast unavailable", "Prognos saknas"),color=Quiet)
            }
        }
        return
    }
    val through=s.clock/3600*3600+72*3600
    val buckets=remember(forecast,first,through,daily,s.nowcast,s.clock,AppLanguage.swedish) {
        if(daily) dailyBuckets(forecast.hours,Instant.ofEpochSecond(first).atZone(weatherZone).toLocalDate(),through,s.nowcast,s.clock)
        else hourlyBuckets(forecast.hours,first,through,s.nowcast,s.clock)
    }
    val solar=remember(forecast.solarEvents,buckets,through) {
        forecast.solarEvents.filter {it.time<through}.mapNotNull {event ->
            solarChartPosition(event.time,buckets)?.let {event to it}
        }
    }
    var selected by remember(s.point.key,daily) { mutableStateOf<Long?>(null) }
    val currentHour=s.clock/3600*3600
    fun isCurrent(bucket: ForecastBucket) = !daily && bucket.start==currentHour
    fun columnColor(bucket: ForecastBucket) = when {
        isCurrent(bucket) -> Accent.copy(alpha=if(bucket.start==selected) .14f else .07f)
        bucket.start==selected -> Accent.copy(alpha=.08f)
        else -> Color.Transparent
    }
    val density=LocalDensity.current
    val columnPixels=with(density) {cell.roundToPx()}
    val columnWidth=with(density) {columnPixels.toDp()}
    val width=with(density) {(columnPixels*buckets.size).toDp()}
    val stickyDay by remember(buckets,columnPixels,scroll,daily) { derivedStateOf {
        if(daily) null else hourlyDayLabel(buckets,scroll.value,columnPixels)
    } }
    var viewportPixels by remember { mutableIntStateOf(0) }
    val snowVisible by remember(forecast,buckets,columnPixels,scroll) { derivedStateOf {
        val left=(scroll.value/columnPixels).coerceIn(0,buckets.lastIndex)
        val right=((scroll.value+viewportPixels.coerceAtLeast(1)-1)/columnPixels).coerceIn(left,buckets.lastIndex)
        hasForecastSnow(forecast.hours,buckets[left].start,minOf(buckets[right].end,through)) ||
            buckets.subList(left,right+1).any { it.weatherType.precipitation in listOf(PrecipitationType.SNOW,PrecipitationType.MIXED) }
    } }
    val maxAmount=max(2.0,ceil(buckets.mapNotNull {it.amount}.maxOrNull() ?: 0.0))
    val temps=buckets.flatMap {listOfNotNull(it.temperature,it.temperatureMax)}
    val low=floor((temps.minOrNull() ?: 0.0)-2)
    val high=max(low+6,ceil((temps.maxOrNull() ?: 0.0)+2))
    // Palette and line/bar presentation follow the supplied reference. Percent and mm are separate scales.
    FlowRow(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=10.dp),
        horizontalArrangement=Arrangement.spacedBy(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Canvas(Modifier.width(20.dp).height(12.dp)) {
                drawLine(Chance,Offset(0f,size.height/2),Offset(size.width,size.height/2),1.5.dp.toPx())
                drawCircle(Chance,2.dp.toPx(),Offset(size.width/2,size.height/2))
            }
            Text(if(daily) uiText(" Max/h, %", " Max/tim, %") else uiText(" Chance, %", " Sannolikhet, %"),color=Quiet,fontSize=12.sp)
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.width(8.dp).height(12.dp).clip(RoundedCornerShape(3.dp)).background(Blue))
            Spacer(Modifier.width(4.dp))
            Text(androidx.compose.ui.res.stringResource(if(snowVisible) R.string.forecast_snow_amount else R.string.forecast_rain_amount),color=Quiet,fontSize=12.sp)
        }
        if(daily) Text(uiText("Midday icons", "Symboler för kl. 12"),color=Quiet,fontSize=10.sp)
    }
    ForecastPanel {
        // One scroll surface keeps the timestamp, weather symbol, chance point and amount bar together.
        Box(Modifier.fillMaxWidth().clipToBounds()) {
        Box(Modifier.fillMaxWidth().onSizeChanged {viewportPixels=it.width}.horizontalScroll(scroll)) {
            Column(Modifier.width(width).drawBehind {
                buckets.forEachIndexed {i,h -> columnHighlight(columnColor(h),i*columnPixels.toFloat(),columnPixels.toFloat())}
            }) {
                Row(Modifier.width(width)) {
                    buckets.forEach { h ->
                        val sunDescription=solar.filter {it.first.time>=h.start && it.first.time<h.end}.joinToString(" ") {(event,_) -> "${event.description} ${timeLabel(event.time)}."}
                        val description=(if (AppLanguage.swedish) "${dateLabel(h.start)} ${if(daily) "Dygnsöversikt. Symbol för klockan 12." else timeLabel(h.start)} ${weatherSymbolDescription(h.weatherCode,h.weatherType.precipitation)}. ${h.weatherType.detail}. Temperatur ${number(h.temperature,0)}${if(daily) " till ${number(h.temperatureMax,0)}" else ""} grader Celsius. Nederbörd ${number(h.amount)} millimeter. ${if(daily) "Högsta sannolikhet per timme" else "Sannolikhet"} ${number(h.probability,0)} procent. Täckning för mängd ${number(h.amountCoverage*100,0)} procent. Vind ${number(h.wind)} meter per sekund, byvind ${number(h.gust)}. $sunDescription" else "${dateLabel(h.start)} ${if(daily) "Daily overview. Midday symbol." else timeLabel(h.start)} ${weatherSymbolDescription(h.weatherCode,h.weatherType.precipitation)}. ${h.weatherType.detail}. Temperature ${number(h.temperature,0)}${if(daily) " to ${number(h.temperatureMax,0)}" else ""} degrees Celsius. Precipitation ${number(h.amount)} millimetres. ${if(daily) "Maximum hourly chance" else "Chance"} ${number(h.probability,0)} percent. Amount coverage ${number(h.amountCoverage*100,0)} percent. Wind ${number(h.wind)} metres per second, gust ${number(h.gust)}. $sunDescription")
                        Column(Modifier.width(columnWidth).height(94.dp).clip(RoundedCornerShape(topStart=12.dp,topEnd=12.dp)).clickable {selected=if(selected==h.start) null else h.start}.semantics(mergeDescendants=true) {contentDescription=description},horizontalAlignment=Alignment.CenterHorizontally) {
                            val local=Instant.ofEpochSecond(h.start).atZone(weatherZone)
                            val dayLabel=daily || (local.hour==0 && local.toLocalDate()!=stickyDay?.day)
                            Text(if(dayLabel) local.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT,AppLanguage.locale) else "",color=Quiet,fontSize=11.sp,lineHeight=14.sp,modifier=Modifier.height(20.dp))
                            Text(if(daily) java.time.format.DateTimeFormatter.ofPattern("d MMM",AppLanguage.locale).withZone(weatherZone).format(Instant.ofEpochSecond(h.start)) else timeLabel(h.start),color=if(isCurrent(h)) Accent else Paper,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                            WeatherSymbol(h.weatherCode,h.isDay,Modifier.size(48.dp),h.weatherType.precipitation)
                        }
                    }
                }
                Canvas(Modifier.width(width).height(184.dp).pointerInput(first,buckets.size,daily,columnPixels) {
                    detectTapGestures {tap -> selected=buckets.getOrNull((tap.x/columnPixels).toInt())?.start}
                }) {
                    val cw=columnPixels.toFloat(); val top=30.dp.toPx()
                    val base=size.height-30.dp.toPx(); val plot=base-top
                    drawLine(Line.copy(alpha=.5f),Offset(0f,top+plot/2),Offset(size.width,top+plot/2),1f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),5.dp.toPx())))
                    buckets.forEachIndexed {i,h ->
                        val x=i*cw
                        h.amount?.takeIf {it>0}?.let {amount ->
                            val bh=(amount/maxAmount*plot*.82f).toFloat().coerceAtLeast(2.dp.toPx())
                            drawRoundRect(Blue,Offset(x+cw*.32f,base-bh),Size(cw*.36f,bh),androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
                        }
                        chartText(h.amount?.let {(if(it==0.0) "0" else number(it))+if(daily && h.amountCoverage<1) "*" else ""} ?: "—",x+cw/2,base+22.dp.toPx(),Accent,12f)
                    }
                    // Gaps in probability break the line; an unknown hour never becomes zero percent.
                    var previous: Offset?=null
                    buckets.forEachIndexed {i,h ->
                        val x=(i+.5f)*cw
                        val chance=h.probability
                        if(chance==null) {previous=null; chartText("—",x,18.dp.toPx(),Quiet,12f)} else {
                            val point=Offset(x,base-(chance/100*plot).toFloat())
                            previous?.let {drawLine(Chance.copy(alpha=.85f),it,point,1.7f.dp.toPx())}
                            drawCircle(Panel,4.5f.dp.toPx(),point); drawCircle(Chance,3.dp.toPx(),point)
                            chartText("${number(chance,0)}%${if(daily && !h.probabilityComplete) "*" else ""}",x,point.y-11.dp.toPx(),Paper,12f)
                            previous=point
                        }
                    }
                    drawLine(Line,Offset(0f,base),Offset(size.width,base),1.dp.toPx())
                    var previousMarker=Float.NEGATIVE_INFINITY
                    solar.forEach { (event,position) ->
                        val actualX=position.toFloat()*cw
                        // Fit each annotation in the gap beside a bar. The faint guide
                        // stays at the exact event time; the clock/icon can sit beside it.
                        val desiredX=if(daily) (floor(position).toFloat()+if(event.sunrise) .16f else .84f)*cw
                            else position.roundToInt()*cw
                        // Sunset and dusk can fall in the same hour: retain both clock labels.
                        val x=(if(daily) desiredX else max(desiredX,previousMarker+34.sp.toPx()))
                            .coerceIn(16.dp.toPx(),size.width-16.dp.toPx())
                        previousMarker=x
                        val sample=x/cw-.5f
                        val left=floor(sample).toInt().coerceIn(0,buckets.lastIndex)
                        val right=ceil(sample).toInt().coerceIn(0,buckets.lastIndex)
                        val a=buckets[left].probability; val b=buckets[right].probability
                        val localChance=if(a!=null && b!=null) a+(b-a)*(sample-floor(sample)) else a ?: b
                        // Low chance runs near the baseline: move the sun above it.
                        val y=if(daily) top+(if(event.dusk) 64.dp else 8.dp).toPx()
                            else if(localChance!=null && localChance<40) top+8.dp.toPx() else base-44.dp.toPx()
                        val color=when {event.dusk -> Chance; event.sunrise -> Amber; else -> Color(0xFFE7A57C)}
                        drawLine(color.copy(alpha=.18f),Offset(actualX,top),Offset(actualX,base),1.dp.toPx(),
                            pathEffect=PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(),4.dp.toPx())))
                        chartText(timeLabel(event.time),x,y+10.dp.toPx(),color,10f)
                        if(event.dusk) duskIcon(Offset(x,y+27.dp.toPx()),color)
                        else solarIcon(Offset(x,y+28.dp.toPx()),event.sunrise,color)
                    }
                }
            }
        }
            stickyDay?.let {label ->
                Text(label.day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT,AppLanguage.locale),
                    color=Quiet,fontSize=11.sp,lineHeight=14.sp,textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                    modifier=Modifier.align(Alignment.TopStart).offset {IntOffset(label.offsetPixels,0)}
                        .width(columnWidth).height(20.dp))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    ForecastPanel {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(uiText("Temperature", "Temperatur"),color=Paper,fontSize=14.sp,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1f))
            Text(if(daily) "°C · min / max" else "°C",color=Quiet,fontSize=12.sp)
        }
        Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
            Canvas(Modifier.width(width).height(112.dp)) {
                val cw=columnPixels.toFloat(); val base=size.height-22.dp.toPx(); val top=26.dp.toPx(); val height=base-top
                var last: Offset?=null; var lastUpper: Offset?=null
                buckets.forEachIndexed {i,h ->
                    val x=(i+.5f)*cw
                    columnHighlight(columnColor(h),i*cw,cw)
                    val temp=h.temperature
                    if(temp==null || (daily && h.temperatureMax==null)) {
                        last=null; lastUpper=null; chartText("—",x,base,Quiet)
                    } else {
                        val p=Offset(x,base-((temp-low)/(high-low)*height).toFloat())
                        if(daily) {
                            val upper=Offset(x,base-((h.temperatureMax!!-low)/(high-low)*height).toFloat())
                            val previousLow=last; val previousHigh=lastUpper
                            if(previousLow!=null && previousHigh!=null) {
                                drawPath(Path().apply {moveTo(previousHigh.x,previousHigh.y);lineTo(upper.x,upper.y);lineTo(p.x,p.y);lineTo(previousLow.x,previousLow.y);close()},Blue.copy(alpha=.08f))
                                drawLine(TempHigh,previousHigh,upper,2.dp.toPx()); drawLine(TempLow,previousLow,p,2.dp.toPx())
                            }
                            drawCircle(TempLow,2.5f.dp.toPx(),p); drawCircle(TempHigh,2.5f.dp.toPx(),upper)
                            val partial=if(h.temperatureComplete) "" else "*"
                            chartText("${number(temp,0)}$partial",p.x,p.y+18.dp.toPx(),Chance)
                            chartText("${number(h.temperatureMax,0)}$partial",upper.x,upper.y-10.dp.toPx(),Paper)
                            last=p; lastUpper=upper
                        } else {
                            last?.let {previous ->
                                drawPath(Path().apply {moveTo(previous.x,base);lineTo(previous.x,previous.y);lineTo(p.x,p.y);lineTo(p.x,base);close()},Blue.copy(alpha=.08f))
                                drawLine(TempHigh,previous,p,2.dp.toPx())
                            }
                            drawCircle(TempHigh,2.5f.dp.toPx(),p); chartText(number(temp,0),p.x,p.y-10.dp.toPx(),Paper)
                            last=p
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    ForecastPanel {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(uiText("Wind", "Vind"),color=Paper,fontSize=14.sp,fontWeight=FontWeight.Medium,modifier=Modifier.weight(1f))
            Text(if(daily) uiText("Mean / max gust · m/s", "Medel / maxby · m/s") else uiText("Speed / gust · m/s", "Hastighet / byvind · m/s"),color=Quiet,fontSize=12.sp)
        }
        Box(Modifier.fillMaxWidth().padding(top=8.dp).horizontalScroll(scroll)) {
            Row(Modifier.width(width)) {
                buckets.forEach {h ->
                    Column(Modifier.width(columnWidth).clip(RoundedCornerShape(12.dp)).background(columnColor(h)).padding(bottom=2.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        WindArrow(h.direction)
                        Spacer(Modifier.height(6.dp)); Text(number(h.wind)+if(daily && !h.windComplete) "*" else "",fontSize=15.sp,fontWeight=FontWeight.Medium,color=Paper)
                        Text(number(h.gust)+if(daily && !h.gustComplete) "*" else "",fontSize=12.sp,color=Quiet)
                    }
                }
            }
        }
    }
    if(daily && buckets.any {it.amountCoverage<1 || !it.probabilityComplete || !it.temperatureComplete || !it.windComplete || !it.gustComplete}) Text(uiText("* Partial day", "* Del av dygnet"),fontSize=12.sp,color=Quiet,modifier=Modifier.padding(top=8.dp))
    selected?.let {stamp -> buckets.find {it.start==stamp}?.let {h ->
        Text((if(daily) (if (AppLanguage.swedish) "${dateLabel(h.start)} · ${number(h.amount)} mm (${number(h.amountCoverage*100,0)} % täckning) · ${number(h.probability,0)} % max/tim" else "${dateLabel(h.start)} · ${number(h.amount)} mm (${number(h.amountCoverage*100,0)}% coverage) · ${number(h.probability,0)}% max/h") else "${timeLabel(h.start)}–${timeLabel(h.end)} · ${number(h.amount)} mm · ${number(h.probability,0)}%") + "\n${h.weatherType.detail}",fontSize=13.sp,color=Accent,modifier=Modifier.padding(vertical=8.dp))
    } }
}

@Composable private fun WindArrow(from: Double?) {
    Canvas(Modifier.size(22.dp).semantics {contentDescription=from?.let { (if (AppLanguage.swedish) "Vind från ${number(it,0)} grader" else "Wind from ${number(it,0)} degrees") } ?: uiText("Wind direction unavailable", "Vindriktning saknas")}) {
        if(from==null) { drawLine(Quiet,Offset(size.width*.3f,size.height/2),Offset(size.width*.7f,size.height/2),2.dp.toPx()); return@Canvas }
        // The arrow points along the wind's travel; the API angle is where it comes FROM.
        rotate(from.toFloat()+180f) {
            drawPath(Path().apply {moveTo(size.width/2,2.dp.toPx());lineTo(size.width*.8f,size.height-3.dp.toPx());lineTo(size.width/2,size.height*.65f);lineTo(size.width*.2f,size.height-3.dp.toPx());close()},Paper)
        }
    }
}

@Composable private fun WeatherSymbol(code: Int?,isDay: Boolean?,modifier: Modifier=Modifier,type: PrecipitationType?=null) {
    val phase=type ?: precipitationType(code)
    val description=weatherSymbolDescription(code,phase)
    var showMeaning by remember(code,isDay,phase) { mutableStateOf(false) }
    val gap=with(LocalDensity.current) {4.dp.roundToPx()}
    val tooltipPosition=remember(gap) {object: PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect,windowSize: IntSize,layoutDirection: LayoutDirection,popupContentSize: IntSize): IntOffset {
            val x=(anchorBounds.center.x-popupContentSize.width/2)
                .coerceIn(0,(windowSize.width-popupContentSize.width).coerceAtLeast(0))
            val above=anchorBounds.top-popupContentSize.height-gap
            val y=(if(above>=0) above else anchorBounds.bottom+gap).coerceIn(0,(windowSize.height-popupContentSize.height).coerceAtLeast(0))
            return IntOffset(x,y)
        }
    }}
    Box(modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel=uiText("Show weather meaning", "Visa vädersymbolens betydelse")) {showMeaning=true}
        .semantics {contentDescription=description},contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(30.dp)) { drawWeatherSymbol(code,isDay,phase) }
        if(showMeaning) {
            Popup(popupPositionProvider=tooltipPosition,onDismissRequest={showMeaning=false},
                properties=PopupProperties(focusable=false,dismissOnClickOutside=true)) {
                Surface(shape=RoundedCornerShape(6.dp),color=Chance,contentColor=Ink,shadowElevation=3.dp) {
                    Text(description,fontSize=12.sp,lineHeight=16.sp,
                        modifier=Modifier.widthIn(max=240.dp).padding(horizontal=8.dp,vertical=4.dp)
                            .semantics {liveRegion=androidx.compose.ui.semantics.LiveRegionMode.Polite})
                }
            }
        }
    }
}

/** Shared native drawing also used for the isolated Android icon preview. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWeatherSymbol(code: Int?,isDay: Boolean?,phase: PrecipitationType?) {
        val u=size.width/32
        val known=code in listOf(0,1,2,3,45,48,51,53,55,56,57,61,63,65,66,67,71,73,75,77,80,81,82,85,86,95,96,97,99)
        if(!known && phase==null) { drawLine(Quiet,Offset(11*u,16*u),Offset(21*u,16*u),2*u); return }
        if(code in listOf(0,1,2) && phase==null) {
            val c=Offset(if(code==0) 16*u else 22*u,if(code==0) 16*u else 10*u)
            when(isDay) {
                true -> {
                    for(i in 0..7) { val a=i*Math.PI/4; drawLine(Amber,Offset(c.x+(7*cos(a)).toFloat()*u,c.y+(7*sin(a)).toFloat()*u),Offset(c.x+(9*cos(a)).toFloat()*u,c.y+(9*sin(a)).toFloat()*u),1.4f*u) }
                    drawCircle(Amber,5*u,c)
                }
                false -> { drawCircle(Paper,6*u,c); drawCircle(Panel,5.5f*u,Offset(c.x+3*u,c.y-2*u)) }
                null -> drawCircle(Paper,5*u,c,style=Stroke(1.5f*u))
            }
        }
        if(code!=0 || phase!=null) {
            drawPath(Path().apply {
                moveTo(7*u,22*u); cubicTo(1*u,22*u,1*u,14*u,6*u,13*u)
                cubicTo(6*u,6*u,15*u,3*u,20*u,8*u); cubicTo(24*u,8*u,26*u,10*u,26*u,13*u)
                cubicTo(33*u,13*u,32*u,22*u,26*u,22*u); close()
            },Chance,style=Stroke(1.6f*u))
        }
        if(phase==PrecipitationType.RAIN) {
            for(i in 0..2) { val x=(9+i*7)*u; drawLine(Blue,Offset(x,25*u),Offset(x-2*u,29*u),1.8f*u) }
        }
        fun snowflake(x: Float) {
            val c=Offset(x*u,27.5f*u)
            for(i in 0..2) {
                val a=i*Math.PI/3
                val d=Offset((cos(a)*3.7).toFloat()*u,(sin(a)*3.7).toFloat()*u)
                drawLine(Paper,c-d,c+d,1.2f*u)
            }
        }
        if(phase==PrecipitationType.SNOW) for(x in listOf(8f,16f,24f)) snowflake(x)
        if(phase==PrecipitationType.MIXED) {
            // Rain–snow–rain, sharing the regular snow icon's six-armed flake.
            for(x in listOf(9f,25f)) drawLine(Blue,Offset(x*u,25*u),Offset((x-2)*u,30*u),1.8f*u)
            snowflake(16f)
        }
        if(code in listOf(45,48) && phase==null) {
            // Match fog-icons-preview.png: crisp mist bars, with room for rime fog's flake.
            fun band(from: Float,to: Float,y: Float) =
                drawLine(Quiet,Offset(from*u,y*u),Offset(to*u,y*u),1.8f*u)
            if(code==48) {
                for(y in listOf(25.5f,29.5f)) {band(4f,11f,y); band(21f,28f,y)}
                snowflake(16f)
            } else {band(6f,26f,25.5f); band(4f,17f,29.5f); band(20f,28f,29.5f)}
        }
        if(code in listOf(95,96,97,99)) drawPath(Path().apply {moveTo(17*u,20*u);lineTo(11*u,27*u);lineTo(16*u,27*u);lineTo(13*u,32*u);lineTo(23*u,24*u);lineTo(18*u,24*u);close()},Amber)
}

@Composable private fun NowcastStrip(s: ScreenState,onClick:()->Unit) {
    val met = s.nowcast
    val fresh = met!=null && s.clock-met.updated in 0..900 && met.coverage=="ok"
    Column(Modifier.fillMaxWidth().clickable(onClick=onClick).padding(top=12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Eyebrow(uiText("Next 2 hours · MET Norway", "Nästa 2 timmar · MET Norway")); Text(if(fresh) "mm/h" else s.metSource.statusLabel,color=Quiet,fontSize=10.sp) }
        if(met!=null && met.rates.any { it.rate!=null }) {
            val rates=met.rates; val maxRate=max(1.0,rates.mapNotNull { it.rate }.maxOrNull() ?: 1.0)
            Canvas(Modifier.fillMaxWidth().height(46.dp).padding(top=8.dp).semantics { contentDescription=(if (AppLanguage.swedish) "Intensitet i MET Norways korttidsprognos för platsen, separat från timprognosen. ${if(fresh) "Aktuell" else "Täckningen är gammal eller saknas"}." else "MET Norway point nowcast rates, separate from the hourly forecast. ${if(fresh) "Fresh" else "Old or unavailable coverage"}.") }) {
                val cell=size.width/rates.size
                rates.forEachIndexed { i,r -> r.rate?.let { val h=(it/maxRate*size.height).toFloat().coerceAtLeast(1f); drawRoundRect(Blue.copy(alpha=if(fresh) .65f else .2f),Offset(i*cell,size.height-h),Size((cell-3).coerceAtLeast(1f),h),androidx.compose.ui.geometry.CornerRadius(2f)) } }
            }
            Row(Modifier.fillMaxWidth().padding(top=4.dp),horizontalArrangement=Arrangement.SpaceBetween) { Text(timeLabel(rates.first().time),fontSize=10.sp,color=Quiet); Text((if (AppLanguage.swedish) "0–${number(maxRate)} mm/h${if(fresh) "" else " · gamla data"}" else "0–${number(maxRate)} mm/h${if(fresh) "" else " · old data"}"),fontSize=10.sp,color=Quiet); Text(timeLabel(rates.last().time),fontSize=10.sp,color=Quiet) }
        } else Text((if (AppLanguage.swedish) "Korttidsprognos för platsen: ${s.metSource.statusLabel.lowercase()}" else "Point nowcast ${s.metSource.statusLabel.lowercase()}"),fontSize=12.sp,color=Quiet,modifier=Modifier.padding(top=12.dp))
    }
}

@Composable private fun RadarPanel(s: ScreenState, placeLabel: String, details: () -> Unit) {
    var selectedTime by remember { mutableStateOf<Long?>(null) }
    var playing by remember { mutableStateOf(false) }
    val index = if(selectedTime==null) s.radar.lastIndex else s.radar.indexOfFirst { it.time==selectedTime }.coerceAtLeast(0)
    val frame = s.radar.getOrNull(index)
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event -> if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP) playing=false }
        owner.lifecycle.addObserver(observer); onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playing,s.radar.size) { while(playing && s.radar.isNotEmpty()) { delay(650); val i=s.radar.indexOfFirst { it.time==selectedTime }.takeIf { it>=0 } ?: s.radar.lastIndex; selectedTime=s.radar[(i+1)%s.radar.size].time } }
    Row(Modifier.fillMaxWidth().padding(vertical=16.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
        Text("Radar",fontSize=18.sp,fontWeight=FontWeight.Medium)
        Row(verticalAlignment=Alignment.CenterVertically) { Text(frame?.let { timeLabel(it.time) } ?: "—",fontSize=22.sp,fontWeight=FontWeight.Light,color=Blue); IconAction("info",uiText("Radar evidence and sources", "Radarunderlag och källor"),details,Quiet) }
    }
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Panel).border(1.dp,Line,RoundedCornerShape(16.dp)).semantics { contentDescription=(if (AppLanguage.swedish) "Georefererat utsnitt av svensk radar kring ${placeLabel}, cirka 302 kilometer brett. ${frame?.let { "Observation ${timeLabel(it.time)}" } ?: "Observation saknas"}. Kartnorr är uppåt. Täckningen för genomskinliga eller grå bildpunkter är inte verifierad." else "Georeferenced Swedish radar crop around ${placeLabel}, about 302 kilometres wide. ${frame?.let { "Observation ${timeLabel(it.time)}" } ?: "No observation available"}. Grid north points up. Transparent or grey pixels have unverified coverage.") }) {
        val width=size.width; val unit=width/150
        for(i in 1..5) { val p=width*i/6; drawLine(Line.copy(alpha=.7f),Offset(p,0f),Offset(p,width)); drawLine(Line.copy(alpha=.7f),Offset(0f,p),Offset(width,p)) }
        fun text(t: String,x: Float,y: Float,c: Int=0xFF95A7B1.toInt(),sizeSp: Float=10f) {
            val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize=sizeSp*density; typeface=android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.NORMAL) }
            paint.color=0xFF0B1115.toInt(); paint.style=android.graphics.Paint.Style.STROKE; paint.strokeWidth=3*density
            drawContext.canvas.nativeCanvas.drawText(t,x,y,paint)
            paint.color=c; paint.style=android.graphics.Paint.Style.FILL
            drawContext.canvas.nativeCanvas.drawText(t,x,y,paint)
        }
        if(frame!=null) {
            // Display-only bilinear enlargement. Keep the 2 km source grid and cached pixels intact;
            // labels/markers below are drawn separately so they stay sharp.
            drawImage(frame.bitmap.asImageBitmap(),dstSize=androidx.compose.ui.unit.IntSize(size.width.toInt(),size.height.toInt()),filterQuality=androidx.compose.ui.graphics.FilterQuality.Low)
            fun place(lat: Double,lon: Double,label: String,target: Boolean=false) {
                val p=Projection.pixel(Projection.project(lat,lon)); val x=((p.first-frame.left)*unit).toFloat(); val y=((p.second-frame.top)*unit).toFloat()
                if(x in 0f..width && y in 0f..width) {
                    if(target) { drawCircle(PointGreen.copy(alpha=.15f),11*density,Offset(x,y)); drawCircle(Ink,5*density,Offset(x,y)); drawCircle(PointGreen,3*density,Offset(x,y)) }
                    else drawCircle(Quiet,2*density,Offset(x,y))
                    text(label,x+8*density,y-7*density,if(target) 0xFFB6F28A.toInt() else 0xFFCAD5DB.toInt())
                }
            }
            place(59.3293,18.0686,"Stockholm"); place(60.6749,17.1413,"Gävle"); place(59.6099,16.5448,"Västerås")
            place(s.point.lat,s.point.lon,placeLabel,true)
        } else text(if(s.refreshing) uiText("Loading radar…", "Hämtar radar…") else uiText("Radar unavailable", "Radar saknas"),20*density,width/2)
        text("N ↑",12*density,23*density)
        val bar=(50000/Projection.pixelMetres*unit).toFloat()
        drawLine(Paper,Offset(width-15*density-bar,width-22*density),Offset(width-15*density,width-22*density),2*density)
        text("50 km",width-15*density-bar,width-30*density)
    }
    Row(Modifier.fillMaxWidth().padding(top=12.dp).semantics { contentDescription=uiText("Recoloured radar echoes, light green for the weakest through light blue and blue to dark blue for the strongest. Qualitative scale.", "Omfärgade radarekon från ljusgrönt för svagast via ljusblått och blått till mörkblått för starkast. Kvalitativ skala.") },verticalAlignment=Alignment.CenterVertically) {
        Text(uiText("Light", "Svagt"),fontSize=12.sp,color=Quiet)
        Box(Modifier.weight(1f).padding(horizontal=12.dp).height(7.dp).clip(RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Brush.horizontalGradient(RadarPalette.stops.map { Color(it) })))
        Text(uiText("Heavy", "Kraftigt"),fontSize=12.sp,color=Quiet)
    }
    Text(uiText("Grey / clear areas may have missing coverage", "Grå eller genomskinliga områden kan sakna täckning"),fontSize=12.sp,color=Quiet,modifier=Modifier.padding(top=8.dp))
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        IconAction(if(playing) "pause" else "play",if(playing) uiText("Pause radar", "Pausa radarn") else uiText("Play radar observations", "Spela upp radarobservationer"),{playing=!playing},Accent)
        Slider(value=index.coerceAtLeast(0).toFloat(),onValueChange={ if(s.radar.isNotEmpty()) { selectedTime=s.radar[it.roundToInt().coerceIn(s.radar.indices)].time; playing=false } },valueRange=0f..max(1,s.radar.lastIndex).toFloat(),modifier=Modifier.weight(1f),enabled=s.radar.size>1)
        IconAction("now",uiText("Latest radar observation", "Senaste radarobservation"),{selectedTime=null;playing=false},Quiet)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) { Text(s.radar.firstOrNull()?.let { timeLabel(it.time) } ?: "—",color=Quiet,fontSize=10.sp); Text(s.radar.lastOrNull()?.let { timeLabel(it.time) } ?: "—",color=Quiet,fontSize=10.sp) }
}

@Composable internal fun LocationRecovery(issue: LocationIssue, recover: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(8.dp), verticalAlignment=Alignment.CenterVertically) {
        Text(issue.message,color=Amber,fontSize=12.sp,modifier=Modifier.weight(1f))
        TextButton(onClick=recover) {Text(issue.action,fontSize=12.sp)}
    }
}

@Composable internal fun LocationMenu(expanded: Boolean, state: LocationState, model: DrizzleViewModel,
    onDismiss:()->Unit, onCurrent:()->Unit, onRecover:()->Unit, onCancel:()->Unit = onDismiss) {
    var editing by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf<String?>(null)}
    var name by androidx.compose.runtime.saveable.rememberSaveable(stateSaver=TextFieldValue.Saver) {mutableStateOf(TextFieldValue(""))}
    val keyboard = LocalSoftwareKeyboardController.current
    fun finishName() { keyboard?.hide(); editing=null }
    val book=state.book
    DropdownMenu(expanded=expanded,onDismissRequest={if(editing!=null) finishName() else onCancel()},
        modifier=Modifier.width(350.dp).heightIn(max=520.dp).background(Panel)) {
        OutlinedTextField(state.query,model::searchPlaces,placeholder={Text(uiText("Search places", "Sök platser"),fontSize=14.sp)},singleLine=true,
            modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=6.dp),
            trailingIcon={if(state.query.isNotEmpty()) IconButton(onClick={model.searchPlaces("")},modifier=Modifier.semantics {contentDescription=uiText("Clear search", "Rensa sökning")}) {Text("×",fontSize=22.sp,color=Quiet)}})
        state.removedPlace?.let { removed ->
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp), verticalAlignment=Alignment.CenterVertically) {
                Text((if (AppLanguage.swedish) "Tog bort ${removed.place.point.name}" else "${removed.place.point.name} removed"), modifier=Modifier.weight(1f), color=Paper,
                    maxLines=2, overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                TextButton(onClick=model::undoPlaceRemoval) { Text(uiText("Undo", "Ångra")) }
            }
        }
        DropdownMenuItem(onClick=onCurrent,
            text={Text(uiText("Current location", "Aktuell plats"),color=if(book.selectedId==CURRENT_LOCATION) Accent else Paper,fontSize=15.sp)},
            leadingIcon={Glyph("now",Accent)},
            trailingIcon={if(state.locating) CircularProgressIndicator(Modifier.size(18.dp),color=Accent,strokeWidth=2.dp)})
        state.locationError?.let { Box(Modifier.padding(horizontal=16.dp)) {LocationRecovery(it,onRecover)} }
        HorizontalDivider(color=Line,modifier=Modifier.padding(vertical=4.dp))
        val query=state.query.trim()
        book.ordered().filter {it.id==editing || it.id==book.favouriteId || query.isEmpty() ||
            it.point.name.contains(query,true) || it.detail.contains(query,true)}.forEach {place ->
            key(place.id) { if(editing==place.id) {
                val focus=remember {FocusRequester()}
                val rowKeyboard=LocalSoftwareKeyboardController.current
                Column(Modifier.fillMaxWidth().padding(horizontal=12.dp)) {
                    OutlinedTextField(name,{name=it.copy(text=it.text.take(60));model.renamePlace(place.id,name.text)},singleLine=true,
                        label={Text(uiText("Place name", "Platsnamn"))},isError=name.text.isBlank(),
                        modifier=Modifier.fillMaxWidth().focusRequester(focus),
                        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),
                        keyboardActions=KeyboardActions(onDone={if(name.text.isNotBlank()) finishName()}),
                        trailingIcon={TextButton(onClick={finishName()},enabled=name.text.isNotBlank()) {Text(uiText("Done", "Klar"))}})
                    if(book.places.size>1) TextButton(onClick={finishName();model.removePlace(place.id)}) {Text(uiText("Delete place", "Ta bort plats"),color=Amber)}
                }
                LaunchedEffect(Unit) {focus.requestFocus(); rowKeyboard?.show()}
            } else DropdownMenuItem(onClick={model.selectPlace(place.id);onDismiss()},
                text={Column {
                    Text(place.point.name,color=if(book.selectedId==place.id) Accent else Paper,fontSize=15.sp,
                        maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if(place.detail.isNotEmpty()) Text(place.detail,color=Quiet,fontSize=10.sp,maxLines=1,
                        overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }},trailingIcon={Row {
                    IconAction("star",(if (AppLanguage.swedish) "Gör ${place.point.name} till favorit" else "Make ${place.point.name} favourite"),{model.favouritePlace(place.id)},if(place.id==book.favouriteId) Amber else Quiet)
                    IconAction("edit",(if (AppLanguage.swedish) "Redigera ${place.point.name}" else "Edit ${place.point.name}"),{
                        editing=place.id;name=TextFieldValue(place.point.name,TextRange(0,place.point.name.length))
                    },Quiet)
                }}) }
        }
        if(query.length>=2) {
            HorizontalDivider(color=Line,modifier=Modifier.padding(vertical=4.dp))
            when {
                state.searching -> Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp),color=Accent,strokeWidth=2.dp)
                    Spacer(Modifier.width(12.dp)); Text(uiText("Searching…", "Söker…"),color=Quiet,fontSize=13.sp)
                }
                state.searchError!=null -> {
                    Text(state.searchError,color=Amber,fontSize=12.sp,modifier=Modifier.padding(horizontal=16.dp))
                    TextButton(onClick={model.searchPlaces(state.query)}) {Text(uiText("Retry search", "Sök igen"))}
                }
                state.results.isEmpty() -> Text(uiText("No places found", "Inga platser hittades"),color=Quiet,fontSize=13.sp,modifier=Modifier.padding(16.dp))
                else -> state.results.forEach {result ->
                    DropdownMenuItem(onClick={model.addPlace(result);onDismiss()},text={Column {
                        Text(result.point.name,color=Paper,fontSize=15.sp)
                        Text(result.detail,color=Quiet,fontSize=11.sp)
                    }},trailingIcon={Text(if(book.places.any {it.point.key==result.point.key}) uiText("Saved", "Sparad") else "+",color=Accent,fontSize=14.sp)})
                }
            }
        }
        Text(uiText("Place search · Open-Meteo / GeoNames", "Platssökning · Open-Meteo / GeoNames"),color=Quiet,fontSize=10.sp,modifier=Modifier.padding(horizontal=16.dp,vertical=8.dp))
    }
}

@Composable private fun SettingsSheet(book: LocationBook, expanded: Boolean, toggleOptions: () -> Unit,
    onLocations:()->Unit, open:(String)->Unit) {
    val context = LocalContext.current
    val daily = remember(context) { ForecastNotifications.settings(context) }
    SheetTitle(uiText("Settings", "Inställningar"))
    SettingsDestination(uiText("Saved locations", "Sparade platser"), book.displayName, onLocations)
    SettingsDestination(androidx.compose.ui.res.stringResource(R.string.daily_forecast), when {
        !daily.enabled -> uiText("Off", "Av")
        !ForecastNotifications.permitted(context) -> uiText("Blocked", "Blockerad")
        else -> daily.time
    }) { open("notifications") }
    HorizontalDivider(Modifier.padding(vertical=8.dp), color=Line)
    SettingsDestination(uiText("Data sources", "Datakällor")) { open("sources") }
    SettingsDestination(uiText("Forecast changes", "Prognosändringar")) { open("changes") }
    Text(uiText("Stockholm time", "Stockholmstid") + " · °C · mm · m/s\n" +
        androidx.compose.ui.res.stringResource(R.string.app_name) + " " + BuildConfig.VERSION_NAME,
        modifier=Modifier.padding(top=16.dp),style=MaterialTheme.typography.bodySmall,color=Quiet)
    Spacer(Modifier.height(8.dp))
    val expansion = if (expanded) uiText("Expanded", "Utfälld") else uiText("Collapsed", "Hopfälld")
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clickable(role=Role.Button,onClick=toggleOptions)
        .semantics { stateDescription=expansion },verticalAlignment=Alignment.CenterVertically) {
        Text(uiText("App settings", "Appinställningar"),Modifier.weight(1f))
        Glyph(if (expanded) "up" else "down",Quiet)
    }
    if (expanded) {
        val language = remember { BringIntoViewRequester() }
        LanguageChoice(Modifier.padding(start=16.dp).bringIntoViewRequester(language))
        LaunchedEffect(language) { language.bringIntoView() }
    }
}

@Composable private fun SettingsDestination(label: String, value: String? = null, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clickable(role=Role.Button,onClick=open)
        .padding(vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f).padding(end=8.dp))
        if (value!=null) Text(value,Modifier.widthIn(max=112.dp).padding(end=6.dp),color=Quiet,
            style=MaterialTheme.typography.bodyMedium,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Glyph("right",Quiet)
    }
}
@Composable private fun AttributionLinks() {
    val uri=LocalUriHandler.current
    listOf("Open-Meteo · CC BY 4.0" to "https://open-meteo.com/", uiText("SMHI · cropped & recoloured observations", "SMHI · beskurna och omfärgade observationer") to "https://www.smhi.se/data/om-smhis-data/villkor-for-anvandning", "MET Norway · CC BY 4.0" to "https://api.met.no/doc/License", uiText("CC BY 4.0 licence", "Licens CC BY 4.0") to "https://creativecommons.org/licenses/by/4.0/").forEach { (text,url) -> TextButton(onClick={uri.openUri(url)},contentPadding=PaddingValues(0.dp)) {Text(text,fontSize=12.sp,color=Blue)} }
}
@Composable private fun SourcesSheet(s: ScreenState,title:Boolean=true,onBack:(()->Unit)?=null) {
    if(title) SheetTitle(uiText("Sources & freshness", "Källor och aktualitet"),onBack)
    Detail(uiText("Open-Meteo · hourly forecast", "Open-Meteo · timprognos"),(if (AppLanguage.swedish) "${s.forecastSource.statusLabel}\nHämtad ${s.forecast?.let { "${dateLabel(it.fetched)} ${timeLabel(it.fetched)} · ${age(it.fetched,s.clock)}" } ?: "—"}${s.forecastSource.error?.let { "\n$it" } ?: ""}" else "${s.forecastSource.statusLabel}\nFetched ${s.forecast?.let { "${dateLabel(it.fetched)} ${timeLabel(it.fetched)} · ${age(it.fetched,s.clock)}" } ?: "—"}${s.forecastSource.error?.let { "\n$it" } ?: ""}"))
    Detail(uiText("Precipitation", "Nederbörd"),uiText("The chart label is Snow when snowfall is forecast in the visible intervals, otherwise Rain (also the fallback for unknown type). Bars still show total precipitation in mm of water equivalent, including mixed rain and snow; not snow depth. Chance covers all precipitation.", "Diagrammet visar Snö när snöfall väntas under de synliga intervallen och annars Regn, även när typen är okänd. Staplarna visar den totala nederbörden i mm omräknad till vatten, inklusive blandat regn och snö. De visar inget snödjup. Sannolikheten gäller all nederbörd."))
    Detail(uiText("Rain / snow symbols", "Symboler för regn och snö"),uiText("Open-Meteo and fresh MET Norway next-hour symbols are compared only within MET's stated period. Rain + snow, either source reporting sleet, or rain/snow together use the mixed icon. Agreement keeps that type; a single usable wet type is retained. A mixed icon can mean source disagreement, not observed sleet. No temperature cutoff is used. Beyond MET symbol coverage, Open-Meteo stands alone. Tap a forecast column for the contributing types and MET valid/update/fetch times.", "Symbolerna från Open-Meteo och aktuella entimmesprognoser från MET Norway jämförs bara inom MET:s angivna period. Den blandade symbolen används om källorna anger olika typer, om någon anger snöblandat regn eller om regn och snö förekommer tillsammans. Om källorna är överens eller bara en har användbar information behålls den typen. Blandad symbol kan alltså betyda att källorna är oense och behöver inte betyda att snöblandat regn har observerats. Ingen temperaturgräns används. Utanför MET:s täckning används bara Open-Meteo. Tryck på en prognoskolumn för att se typerna och tiderna för MET:s giltighet, uppdatering och hämtning."))
    Detail(uiText("Sun & dusk", "Sol och skymning"),uiText("Sunrise/sunset: Open-Meteo. Moon icon: calculated civil dusk (Sun 6° below the horizon), using the selected coordinates and date with NOAA/Meeus solar equations. This is not moonrise or moon phase. Cloud, terrain and trees can reduce playable light earlier; in summer there may be no civil dusk. Times use Stockholm time.", "Soluppgång och solnedgång kommer från Open-Meteo. Månsymbolen visar slutet på den borgerliga skymningen när solen står 6° under horisonten, beräknat för vald plats och dag med NOAA:s och Meeus solekvationer. Den visar varken månuppgång eller månfas. Moln, terräng och träd kan göra det för mörkt att spela tidigare. På sommaren tar den borgerliga skymningen ibland aldrig slut. Alla tider anges i Stockholmstid."))
    Detail(uiText("MET Norway · point nowcast", "MET Norway · korttidsprognos för platsen"),(if (AppLanguage.swedish) "${s.metSource.statusLabel}\nUppdaterad ${s.nowcast?.let { "${dateLabel(it.updated)} ${timeLabel(it.updated)} · ${age(it.updated,s.clock)}" } ?: "—"}\nHämtad ${s.metSource.fetched?.let {timeLabel(it)} ?: "—"} · täckning ${s.nowcast?.coverage ?: "okänd"}${s.metSource.error?.let { "\n$it" } ?: ""}" else "${s.metSource.statusLabel}\nUpdated ${s.nowcast?.let { "${dateLabel(it.updated)} ${timeLabel(it.updated)} · ${age(it.updated,s.clock)}" } ?: "—"}\nFetched ${s.metSource.fetched?.let {timeLabel(it)} ?: "—"} · coverage ${s.nowcast?.coverage ?: "unknown"}${s.metSource.error?.let { "\n$it" } ?: ""}"))
    Detail(uiText("SMHI · radar observations", "SMHI · radarobservationer"),(if (AppLanguage.swedish) "${s.radarSource.statusLabel}\nObserverad ${s.radar.lastOrNull()?.let { "${dateLabel(it.time)} ${timeLabel(it.time)} · ${age(it.time,s.clock)}" } ?: "—"}\nHämtad ${s.radarSource.fetched?.let {timeLabel(it)} ?: "—"}${s.radarSource.error?.let { "\n$it" } ?: ""}" else "${s.radarSource.statusLabel}\nObserved ${s.radar.lastOrNull()?.let { "${dateLabel(it.time)} ${timeLabel(it.time)} · ${age(it.time,s.clock)}" } ?: "—"}\nFetched ${s.radarSource.fetched?.let {timeLabel(it)} ?: "—"}${s.radarSource.error?.let { "\n$it" } ?: ""}"))
    Detail(uiText("Radar display", "Radarvisning"),uiText("Smoothed enlargement of ~2 km cells. Recoloured for display; no additional weather detail. Clear/grey coverage remains uncertain.", "Utjämnad förstoring av rutor på cirka 2 km. Omfärgningen underlättar visning men ger inga ytterligare väderdetaljer. Täckningen i genomskinliga och grå områden är osäker."))
    Text(uiText("Freshness uses observation/update time where supplied. A recent download can contain old weather. Local radar movement is an app estimate and is disabled until the PNG coverage encoding is verified.", "Aktualiteten utgår från observations- eller uppdateringstiden när den finns. En ny hämtning kan innehålla gamla väderdata. Lokal radarrörelse är appens egen uppskattning och är avstängd tills PNG-bildernas kodning av täckning har verifierats."),color=Quiet,fontSize=12.sp)
    Spacer(Modifier.height(12.dp)); AttributionLinks()
}
@Composable private fun ChangesSheet(s: ScreenState,onBack:()->Unit) {
    SheetTitle(uiText("Forecast changes", "Prognosändringar"),onBack)
    val previous=s.previous
    if(previous==null) { Text(uiText("Collecting the first forecast", "Hämtar den första prognosen"),fontSize=17.sp); Text(uiText("Comparisons appear after a later fetch changes the same forecast hours. Only forecasts actually collected by this app are retained.", "Jämförelser visas när en senare hämtning ändrar samma prognostimmar. Bara prognoser som appen har hämtat sparas."),color=Quiet,fontSize=13.sp,modifier=Modifier.padding(top=12.dp)) }
    else {
        Text("${dateLabel(previous.fetched)} ${timeLabel(previous.fetched)} → ${s.forecast?.let {timeLabel(it.fetched)} ?: "—"}",color=Quiet,fontSize=12.sp)
        Spacer(Modifier.height(18.dp))
        Text(uiText("Same valid hour · previous → latest", "Samma prognostimme · föregående → senaste"),color=Accent,fontSize=12.sp)
        val diff=changes(previous,s.forecast).filter { it.end>s.clock }.take(72)
        if(diff.isEmpty()) Text(uiText("No changes at shared future hours.", "Inga ändringar för gemensamma kommande timmar."),color=Quiet,modifier=Modifier.padding(top=14.dp))
        diff.forEach { c ->
            Row(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                Text("${dateLabel(c.end-3600)}\n${timeLabel(c.end-3600)}–${timeLabel(c.end)}",fontSize=12.sp)
                Column(horizontalAlignment=Alignment.End) { Text("${number(c.previous.amount)} → ${number(c.latest.amount)} mm",color=Blue,fontSize=13.sp); Text("${number(c.previous.probability,0)} → ${number(c.latest.probability,0)}% / h",color=Quiet,fontSize=11.sp) }
            }; HorizontalDivider(color=Line)
        }
    }
}

