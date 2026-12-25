/**
 * ほかの Mod 向けの公開 API（詳細設計 16章）。ここにあるものだけを約束する。
 * サーバースレッドから呼ぶ。本 Mod を任意依存にする時は、入っているか（FabricLoader.isModLoaded("ak_spare_earth")）を
 * 確かめてから、このパッケージを使うクラスを読み込む。
 */
package com.akf.sparearth.api;
