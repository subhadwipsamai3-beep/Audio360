    @SuppressLint("SetJavaScriptEnabled")
    private fun solveStreamViaHiddenWebView(videoId: String, onStreamCaptured: (String?) -> Unit) {
        mainHandler.post {
            try {
                hiddenWebView?.destroy()
                var solved = false
                val wv = WebView(context)
                hiddenWebView = wv

                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    blockNetworkImage = true
                    userAgentString = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                }

                val timeoutRunnable = Runnable {
                    if (!solved) {
                        solved = true
                        try { wv.stopLoading(); wv.destroy() } catch (_: Exception) {}
                        onStreamCaptured(null)
                    }
                }
                mainHandler.postDelayed(timeoutRunnable, 14000)

                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val reqUrl = request?.url?.toString() ?: ""
                        if (!solved && reqUrl.contains("googlevideo." + "com/videoplayback") &&
                            (reqUrl.contains("mime=audio") || reqUrl.contains("itag=140") || reqUrl.contains("itag=251"))
                        ) {
                            solved = true
                            mainHandler.removeCallbacks(timeoutRunnable)
                            val cleanUrl = reqUrl
                                .replace(Regex("&range=[0-9-]+"), "")
                                .replace(Regex("&rn=[0-9]+"), "")
                                .replace(Regex("&rbuf=[0-9]+"), "")
                            mainHandler.post {
                                try { wv.stopLoading(); wv.destroy() } catch (_: Exception) {}
                                onStreamCaptured(cleanUrl)
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        view?.evaluateJavascript(
                            "(function(){setInterval(function(){var v=document.querySelector('video');if(v){v.muted=true;v.volume=0;}},50);var btn=document.querySelector('.ytp-large-play-button, button[aria-label*=\"Play\"]');if(btn)btn.click();})();",
                            null
                        )
                    }
                }

                val mobileWatchUrl = "https://m.youtube." + "com/watch?v=$videoId"
                wv.loadUrl(mobileWatchUrl)
            } catch (_: Exception) {
                onStreamCaptured(null)
            }
        }
    }
