#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
NiSA桌面 演示数据注入器(纯标准库,无需安装任何依赖)。

原理:通过 adb 发送高德车机版标准协议广播,把桌面喂成各种状态。
广播造的数据会自然过期(与真机行为一致),App 内零模拟代码。

用法(手机开 USB 调试并连接):
  python tools/demo_broadcast.py list              场景列表
  python tools/demo_broadcast.py all               全流程自动播一遍
  python tools/demo_broadcast.py 全要素            单场景
  python tools/demo_broadcast.py 红灯 -s <serial>  指定设备

帧过期与补帧(与真车行为一致):
  10001 导航 30s / 60073 红绿灯 10s / 60021 巡航 30s / 13011 路况 60s,
  因此每个场景在停留期间自动补帧;红绿灯另有 8 秒防幽灵灯冷却,
  先发导航帧 -> 等 9 秒 -> 再发灯,补帧发同一份导航避免清灯。
"""
import argparse
import math
import shlex
import subprocess
import sys
import time

PKG = "io.github.ybshayu.ns"
ACT = "AUTONAVI_STANDARD_BROADCAST_SEND"
ENTRY = PKG + "/.HomeActivity"

SERIAL = []


def run(cmd):
    subprocess.run(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def sh(remote):
    run(["adb"] + SERIAL + ["shell", remote])


def b(extras):
    """定向协议广播;extras 形如 --ei KEY_TYPE 10001 --es CUR_ROAD_NAME '建设大道'"""
    run(["adb"] + SERIAL + ["shell"] +
        ["am", "broadcast", "-a", ACT, "-p", PKG] + split_extras(extras))


def split_extras(s):
    """按空格拆分,但保留单引号包裹的段(载荷 JSON 原样送达设备 shell)。"""
    out, buf, q = [], "", False
    for ch in s:
        if ch == "'":
            q = not q
            buf += ch
        elif ch == " " and not q:
            if buf:
                out.append(buf)
            buf = ""
        else:
            buf += ch
    if buf:
        out.append(buf)
    return out


def say(s):
    print("  · " + s)


def head(s):
    print("\n== " + s + " ==")


def hold(sec):
    time.sleep(sec)


def nav_frame(**kw):
    """10001 导航帧;关键字段:road next icon dis speed time route_dis route_time
    limit cam_dist cam_type cam_speed dir roundabout"""
    m = {
        "--ei": [("KEY_TYPE", 10001)],
        "--es": [("CUR_ROAD_NAME", kw.get("road", "")),
                 ("NEXT_ROAD_NAME", kw.get("next", ""))],
    }
    ints = {"ICON": kw.get("icon"), "NEW_ICON": kw.get("icon"),
            "SEG_REMAIN_DIS": kw.get("dis"), "SEG_REMAIN_TIME": kw.get("time"),
            "ROUTE_REMAIN_DIS": kw.get("route_dis"), "ROUTE_REMAIN_TIME": kw.get("route_time"),
            "CUR_SPEED": kw.get("speed"), "LIMITED_SPEED": kw.get("limit"),
            "CAMERA_DIST": kw.get("cam_dist"), "CAMERA_TYPE": kw.get("cam_type"),
            "CAMERA_SPEED": kw.get("cam_speed"), "CAR_DIRECTION": kw.get("dir"),
            "ROUNG_ABOUT_NUM": kw.get("roundabout")}
    toks = []
    for k, v in m["--ei"]:
        toks += ["--ei", k, str(v)]
    for k, v in m["--es"]:
        toks += ["--es", k, "'%s'" % v]
    for k, v in ints.items():
        if v is not None:
            toks += ["--ei", k, str(v)]
    return " ".join(toks)


def hold_nav(sec, nav):
    """停留期间每 10 秒补一次导航帧(10001 只有 30 秒有效期)"""
    for _ in range(math.ceil(sec / 10)):
        b(nav)
        hold(10)


def lanes(pairs):
    """13012 车道数据(不过期,存内存;换场景先重启桌面)"""
    payload = '{"drive_way_enabled":true,"drive_way_info":[' + pairs + "]}"

    run(["adb"] + SERIAL + ["shell"] +
        ["am", "broadcast", "-a", ACT, "-p", PKG,
         "--ei", "KEY_TYPE", "13012",
         "--es", "EXTRA_DRIVE_WAY", "'" + payload + "'"])


def tmc(payload):
    """13011 路况条"""
    run(["adb"] + SERIAL + ["shell"] +
        ["am", "broadcast", "-a", ACT, "-p", PKG,
         "--ei", "KEY_TYPE", "13011",
         "--es", "EXTRA_TMC_SEGMENT", "'" + payload + "'"])


def tl(status, left, ndir):
    """60073 红绿灯一帧"""
    b("--ei KEY_TYPE 60073 --ei trafficLightStatus %d "
      "--ei redLightCountDownSeconds %d --ei greenLightLastSecond 3 --ei dir %d"
      % (status, left, ndir))


def hold_tl(sec, status, left, nav):
    """红绿灯保活:每 4 秒补同一份导航 + 一帧灯,秒数同步递减"""
    for _ in range(int(sec / 4)):
        left = max(1, left - 4)
        if nav:
            b(nav)
        tl(status, left, 2 if status == 1 else 1)
        hold(4)


def restart():
    sh("am force-stop " + PKG)
    hold(1)
    sh("am start -n " + ENTRY)


def music_meta(attr, val):
    run(["adb"] + SERIAL + ["shell"] +
        ["am", "broadcast", "-a", "android.bluetooth.anw.action.A2DP_METADATA",
         "-p", PKG, "--ei", "Attribute_id", str(attr),
         "--es", "MetaData", "'" + val + "'"])


# ---------------- 场景 ----------------

SCENES = {}

def scene(name, aliases=()):
    def deco(fn):
        SCENES[name] = fn
        for a in aliases:
            SCENES[a] = fn
        return fn
    return deco


@scene("空闲", ("idle",))
def sc_idle():
    head("空闲(无导航、无音乐)")
    say("重启桌面:顺带清掉内存里的车道数据")
    restart()
    say("看导航卡:大数字车速 + 底部快捷入口")
    hold(8)


@scene("巡航", ("cruise",))
def sc_cruise():
    head("巡航 · 当前道路(60021)")
    sh("am force-stop " + PKG); hold(1); sh("am start -n " + ENTRY)
    frame = ("--ei KEY_TYPE 60021 --es curRoadName '建设大道'")
    for _ in range(3):
        b(frame); hold(10)
    say("看导航卡:当前道路名 + 高速/回家/公司入口")


def _nav_scene(title, **kw):
    head(title)
    nav = nav_frame(**kw)
    b(nav)
    hold_nav(12, nav)


@scene("直行", ("straight",))
def sc_straight():
    _nav_scene("导航 · 直行(ICON 9)",
               road="深南大道", next="香蜜湖路", icon=9, dis=320,
               route_dis=12400, speed=60)


@scene("左转", ("left",))
def sc_left():
    _nav_scene("导航 · 左转(ICON 2)",
               road="金田路", next="福华三路", icon=2, dis=180,
               route_dis=8600, speed=45)


@scene("右转", ("right",))
def sc_right():
    _nav_scene("导航 · 右转(ICON 3)",
               road="深南大道", next="香蜜湖路", icon=3, dis=90,
               route_dis=6800, speed=38)


@scene("掉头", ("uturn",))
def sc_uturn():
    _nav_scene("导航 · 掉头(ICON 8)",
               road="香蜜湖路", next="香蜜湖路", icon=8, dis=150,
               route_dis=5600, speed=22)


@scene("反向掉头", ("uturn2",))
def sc_uturn2():
    _nav_scene("导航 · 反向掉头(ICON 19)",
               road="华山南路", next="华山南路", icon=19, dis=200,
               route_dis=4100, route_time=300, speed=15)


@scene("环岛出口", ("roundabout",))
def sc_roundabout():
    head("导航 · 环岛出口(ICON 11 + 第 3 出口)")
    nav = nav_frame(road="滨河大道", next="环岛", icon=11, dis=500,
                    dir=3, roundabout=3, speed=34)
    b(nav); hold_nav(12, nav)


@scene("途经点", ("via",))
def sc_via():
    _nav_scene("导航 · 途经点(ICON 10)",
               road="同华大道", next="高速服务区", icon=10, dis=800,
               route_dis=9800, route_time=700, speed=60)


@scene("服务区", ("service",))
def sc_service():
    _nav_scene("导航 · 服务区(ICON 13)",
               road="京昆高速", next="德阳服务区", icon=13, dis=2000,
               route_dis=30000, route_time=1800, speed=100)


@scene("收费站", ("toll",))
def sc_toll():
    _nav_scene("导航 · 收费站(ICON 14)",
               road="京昆高速", next="德阳收费站", icon=14, dis=1500,
               route_dis=28000, route_time=1700, speed=95)


@scene("隧道", ("tunnel",))
def sc_tunnel():
    _nav_scene("导航 · 隧道(ICON 16)",
               road="京昆高速", next="白云隧道", icon=16, dis=900,
               route_dis=26000, route_time=1500, speed=80)


@scene("沿当前道路", ("keeproad",))
def sc_keeproad():
    _nav_scene("导航 · 沿当前道路(ICON 20 虚线直行)",
               road="环璧南路", next="玉璋路", icon=20, dis=5209,
               time=556, route_dis=12680, route_time=1665, speed=13)


LANE3 = ('{"drive_way_number":1,"drive_way_lane_Back_icon":"1"},'
         '{"drive_way_number":2,"drive_way_lane_Back_icon":"15","trafficLaneAdvised":true},'
         '{"drive_way_number":3,"drive_way_lane_Back_icon":"4"}')
LANE5 = ('{"drive_way_number":1,"drive_way_lane_Back_icon":"1"},'
         '{"drive_way_number":2,"drive_way_lane_Back_icon":"0"},'
         '{"drive_way_number":3,"drive_way_lane_Back_icon":"15","trafficLaneAdvised":true},'
         '{"drive_way_number":4,"drive_way_lane_Back_icon":"0"},'
         '{"drive_way_number":5,"drive_way_lane_Back_icon":"4"}')
LANE8 = ('{"drive_way_number":1,"drive_way_lane_Back_icon":"1"},'
         '{"drive_way_number":2,"drive_way_lane_Back_icon":"0"},'
         '{"drive_way_number":3,"drive_way_lane_Back_icon":"0"},'
         '{"drive_way_number":4,"drive_way_lane_Back_icon":"15","trafficLaneAdvised":true},'
         '{"drive_way_number":5,"drive_way_lane_Back_icon":"0"},'
         '{"drive_way_number":6,"drive_way_lane_Back_icon":"0"},'
         '{"drive_way_number":7,"drive_way_lane_Back_icon":"4"},'
         '{"drive_way_number":8,"drive_way_lane_Back_icon":"0"}')
LANE_MULTI = ('{"drive_way_number":1,"drive_way_lane_Back_icon":"1"},'
              '{"drive_way_number":2,"drive_way_lane_Back_icon":"15","trafficLaneAdvised":true},'
              '{"drive_way_number":3,"drive_way_lane_Back_icon":"15","trafficLaneAdvised":true},'
              '{"drive_way_number":4,"drive_way_lane_Back_icon":"15","trafficLaneAdvised":true},'
              '{"drive_way_number":5,"drive_way_lane_Back_icon":"4"}')

# 语义必须自洽:total = 已走过(passed) + residual,且 tmc_info 各段 distance 合计
# 必须 >= total(实车样本 12400 总距 = 已走 6200 + 剩余 6200,段距 9840+3677+22)。
# 旧载荷 4 段合计仅 4000m < passed 6200m,trimTmc 全部裁光 -> 路况条不显示。
# 现在:第 1 段 6000m 模拟"已走过"(裁掉),后 3 段 6200m 正好是剩余,裁剪后剩绿/缓/拥。
TMC_FULL = ('{"tmc_segment_enabled":true,"finish_distance":12400,"residual_distance":6200,'
            '"total_distance":12400,"tmc_info":['
            '{"tmc_segment_number":1,"tmc_segment_distance":6000,"tmc_segment_percent":0,"tmc_status":10},'
            '{"tmc_segment_number":2,"tmc_segment_distance":3100,"tmc_segment_percent":50,"tmc_status":1},'
            '{"tmc_segment_number":3,"tmc_segment_distance":3100,"tmc_segment_percent":30,"tmc_status":2},'
            '{"tmc_segment_number":4,"tmc_segment_distance":20,"tmc_segment_percent":20,"tmc_status":3}]}')


@scene("车道3", ("lane3",))
def sc_lane3():
    head("车道 · 3 格(第 2 格推荐)")
    nav = nav_frame(road="金田路", next="福华三路", icon=2, dis=180,
                    route_dis=8600, speed=45)
    lanes(LANE3)
    b(nav)
    say("看导航卡:3 条车道,中间为推荐样式")
    hold_nav(15, nav)


@scene("车道5", ("lane5",))
def sc_lane5():
    head("车道 · 5 格(第 3 格推荐)")
    nav = nav_frame(road="深南大道", next="香蜜湖路", icon=9, dis=320,
                    route_dis=12400, speed=60)
    lanes(LANE5)
    b(nav)
    hold_nav(15, nav)


@scene("车道8", ("lane8",))
def sc_lane8():
    head("车道 · 8 格(最满一屏)")
    nav = nav_frame(road="北环大道", next="侨香路", icon=9, dis=420,
                    route_dis=15000, speed=55)
    lanes(LANE8)
    b(nav)
    hold_nav(15, nav)


@scene("车道多推荐", ("lanemulti",))
def sc_lane_multi():
    head("车道 · 5 格里 3 条推荐")
    nav = nav_frame(road="金田路", next="福华三路", icon=2, dis=180,
                    route_dis=8600, speed=45)
    lanes(LANE_MULTI)
    b(nav)
    say("看极简卡:推荐车道蓝底白箭头,文字「请走第 2、3、4 车道」")
    hold_nav(15, nav)


@scene("红灯", ("red",))
def sc_red():
    head("红绿灯 · 红灯倒计时")
    nav = nav_frame(road="福华三路", next="益田路", icon=9, dis=260,
                    route_dis=9800, speed=0)
    b(nav)
    say("先发导航,等 9 秒过防幽灵灯冷却…")
    hold(9)
    tl(1, 60, 2)
    say("看导航卡:红灯 + 秒数往下走")
    hold_tl(24, 1, 56, nav)


@scene("绿灯", ("green",))
def sc_green():
    head("红绿灯 · 绿灯倒计时")
    nav = nav_frame(road="福华三路", next="益田路", icon=9, dis=120,
                    route_dis=9800, speed=18)
    b(nav)
    hold(9)
    tl(4, 15, 1)
    say("看导航卡:绿灯 + 秒数")
    hold_tl(16, 4, 12, nav)


@scene("电子眼", ("camera",))
def sc_camera():
    head("电子眼 · 限速牌 + 超速车速 + 剩余距离")
    nav = nav_frame(road="北环大道", next="北环大道", icon=9, dis=1200,
                    route_dis=6200, route_time=480, limit=60,
                    cam_dist=340, cam_type=1, cam_speed=60, speed=78)
    b(nav)
    say("看导航卡:限速 60 + 当前 78(超速)+ 电子眼 340 米")
    hold_nav(16, nav)


@scene("路况", ("tmc",))
def sc_tmc():
    head("路况条 · 畅通/缓行/拥堵/严重")
    nav = nav_frame(road="北环大道", next="侨香路", icon=9, dis=800,
                    route_dis=12400, speed=52)
    lanes('{"drive_way_number":1,"drive_way_lane_Back_icon":"0"},'
          '{"drive_way_number":2,"drive_way_lane_Back_icon":"0"}')
    tmc(TMC_FULL)
    b(nav)
    say("看卡片底部:彩色路况条(绿/琥珀/红/深红)")
    hold_nav(16, nav)


@scene("音乐", ("music",))
def sc_music():
    head("音乐 · 播放中(曲名/专辑/时长/歌词)")
    music_meta(2, "夜空中最亮的星")
    music_meta(3, "世界")
    music_meta(7, "252000")
    run(["adb"] + SERIAL + ["shell", "am", "broadcast",
        "-a", "android.bluetooth.anw.action.A2DP_PLAYSTATUS",
        "-p", PKG, "--ei", "PlayStatus", "1"])
    say("看音乐卡:曲名 + 歌手 + 进度条 + 歌词逐行换")
    for line in ("夜空中最亮的星", "能否听清", "那仰望的人",
                 "心底的孤独和叹息", "我祈祷拥有一颗透明的心灵", "和会流泪的眼睛"):
        music_meta(1, line)
        hold(4)


@scene("音乐暂停", ("musicpause",))
def sc_music_pause():
    head("音乐 · 已暂停")
    run(["adb"] + SERIAL + ["shell", "am", "broadcast",
        "-a", "android.bluetooth.anw.action.A2DP_PLAYSTATUS",
        "-p", PKG, "--ei", "PlayStatus", "0"])
    say("看音乐卡:暂停图标")
    hold(10)


@scene("全要素", ("allinone",))
def sc_allinone():
    head("全要素:导航 + 车道 + 红灯 + 电子眼 + 路况同屏")
    nav = nav_frame(road="金田路", next="深南大道", icon=2, dis=90,
                    route_dis=5200, route_time=660, limit=60,
                    cam_dist=210, cam_type=1, cam_speed=60, speed=42)
    lanes(LANE5)
    tmc(TMC_FULL.replace("5200", "5200").replace("12400", "5200")
        .replace("6200", "3100"))
    b(nav)
    say("先发导航,等 9 秒过冷却…")
    hold(9)
    tl(1, 42, 2)
    say("看极简导航卡:转向 + 车道 + 红灯 + 电子眼 + 路况条全在")
    hold_tl(24, 1, 38, nav)


def say(s):
    print("  · " + s)


def main():
    global SERIAL
    ap = argparse.ArgumentParser(description="NiSA桌面 演示数据注入器")
    ap.add_argument("scene", nargs="?", default="all", help="场景名(见 list)")
    ap.add_argument("-s", "--serial", default="", help="adb 设备序列号")
    ap.add_argument("-l", "--list", action="store_true", help="列出场景")
    args = ap.parse_args()
    if args.serial:
        SERIAL = ["-s", args.serial]

    name = args.scene
    if args.list or name in ("list", "列表"):
        print(" / ".join(SCENES))
        return

    if name == "all":
        order = ["空闲", "巡航", "直行", "左转", "右转", "掉头", "环岛出口",
                 "途经点", "服务区", "收费站", "隧道", "沿当前道路",
                 "车道3", "车道5", "车道8", "车道多推荐",
                 "红灯", "绿灯", "电子眼", "路况", "音乐", "全要素"]
        print("全流程播放(每场景后自动重启清车道内存)…")
        for n in order:
            fn = SCENES.get(n)
            if not fn:
                continue
            fn()
            if n not in ("红灯", "绿灯", "全要素", "空闲"):
                restart()  # 车道数据不过期,换场景前重启
        print("\n播放完毕。")
        return

    fn = SCENES.get(name)
    if not fn:
        print("未知场景:", name)
        print("可用:", " / ".join(SCENES))
        sys.exit(2)
    fn()


if __name__ == "__main__":
    main()
