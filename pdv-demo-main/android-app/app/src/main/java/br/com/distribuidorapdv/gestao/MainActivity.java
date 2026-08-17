package br.com.distribuidorapdv.gestao;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String ENDERECO = "https://runner-stench-choosy.ngrok-free.dev/app";
    private static final long INTERVALO_RECONEXAO_MS = 5000;
    private WebView web;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean exibindoErro;
    private final Runnable tentarReconectar = () -> {
        if (exibindoErro) carregarSistema();
    };

    @Override public void onCreate(Bundle estado) {
        super.onCreate(estado);
        prefs = getSharedPreferences("pdv", MODE_PRIVATE);
        instalarRelatorioDeFalha();
        montarWebView();

        String falha = prefs.getString("ultima_falha", "");
        if (!falha.isEmpty()) {
            prefs.edit().remove("ultima_falha").apply();
            new AlertDialog.Builder(this).setTitle("Falha registrada")
                .setMessage(falha).setPositiveButton("Fechar", (d,w) -> finish()).show();
            return;
        }

        carregarSistema();
    }

    private void carregarSistema() {
        exibindoErro = false;
        handler.removeCallbacks(tentarReconectar);
        Map<String, String> cabecalhos = new HashMap<>();
        cabecalhos.put("ngrok-skip-browser-warning", "1");
        web.loadUrl(ENDERECO, cabecalhos);
    }

    private void instalarRelatorioDeFalha() {
        Thread.UncaughtExceptionHandler original = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, erro) -> {
            StringWriter texto = new StringWriter();
            erro.printStackTrace(new PrintWriter(texto));
            String detalhe = texto.toString();
            if (detalhe.length() > 1800) detalhe = detalhe.substring(0, 1800);
            prefs.edit().putString("ultima_falha", detalhe).commit();
            if (original != null) original.uncaughtException(thread, erro);
        });
    }

    private void montarWebView() {
        FrameLayout raiz = new FrameLayout(this);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(7,18,15));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        // O ngrok gratuito exibe um aviso para navegadores comuns. Um User-Agent
        // proprio identifica este WebView como o aplicativo e vale para todas as
        // navegacoes, recursos e chamadas da API, nao apenas para a primeira tela.
        web.getSettings().setUserAgentString("DistribuidoraPDV-Mobile/1.2.0");
        web.setWebViewClient(new WebViewClient() {
            private boolean bloquearTelaDeVendas(String endereco) {
                if (endereco == null) return false;
                Uri uri = Uri.parse(endereco);
                if ("/".equals(uri.getPath())) {
                    web.loadUrl(ENDERECO);
                    return true;
                }
                return false;
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return bloquearTelaDeVendas(request.getUrl().toString());
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return bloquearTelaDeVendas(url);
            }

            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (exibindoErro) return;
                if (url != null && url.startsWith("https://runner-stench-choosy.ngrok-free.dev")) {
                    view.evaluateJavascript(
                        "(function(){var t=(document.body&&document.body.innerText||'').toLowerCase();"
                        + "return t.indexOf('new cloud endpoint')>=0||t.indexOf('powered by ngrok')>=0;})()",
                        resultado -> { if ("true".equals(resultado)) mostrarErroRede(); }
                    );
                }
                // Mantem a interface administrativa mesmo quando o servidor do
                // computador ainda e uma versao anterior do sistema.
                String protegerAreaMobile = "javascript:(function(){"
                    + "document.querySelectorAll('a,button,span').forEach(function(e){"
                    + "var t=(e.textContent||'').trim();"
                    + "if(t.indexOf('[F1] Vendas')>=0){e.style.display='none';}"
                    + "if(t.indexOf('Voltar ao PDV')>=0){"
                    + "e.textContent='Voltar ao painel';e.onclick=function(x){x.preventDefault();location.href='/app';};"
                    + "if(e.tagName==='A')e.href='/app';}"
                    + "});})()";
                view.evaluateJavascript(protegerAreaMobile, null);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request,
                                                  android.webkit.WebResourceError error) {
                if (request.isForMainFrame()) mostrarErroRede();
            }

            @Override public void onReceivedError(WebView view, int codigo, String descricao, String url) {
                if (android.os.Build.VERSION.SDK_INT < 23 && url != null && url.equals(view.getUrl())) {
                    mostrarErroRede();
                }
            }

            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                                       WebResourceResponse response) {
                if (request.isForMainFrame() && response.getStatusCode() >= 400) mostrarErroRede();
            }
        });
        raiz.addView(web, new FrameLayout.LayoutParams(-1,-1));
        setContentView(raiz);
    }

    private void mostrarErroRede() {
        if (exibindoErro) return;
        exibindoErro = true;
        String html="<html><body style='background:#07120f;color:white;font-family:sans-serif;padding:40px'>"
            +"<h2>Nao foi possivel abrir o sistema</h2>"
            +"<p>Confirme se o computador esta ligado, conectado a internet e com o Distribuidora PDV aberto.</p>"
            +"<button style='border:0;border-radius:12px;padding:14px 22px;background:#059669;color:white;font-size:16px;font-weight:bold' "
            +"onclick=\"location.href='"+ENDERECO+"'\">Tentar novamente</button>"
            +"<p style='color:#9fc4b7;font-size:14px'>Reconectando automaticamente...</p></body></html>";
        web.loadDataWithBaseURL(ENDERECO,html,"text/html","UTF-8",null);
        handler.removeCallbacks(tentarReconectar);
        handler.postDelayed(tentarReconectar, INTERVALO_RECONEXAO_MS);
    }

    @Override protected void onResume() {
        super.onResume();
        if (exibindoErro) carregarSistema();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(tentarReconectar);
        if (web != null) web.destroy();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        Uri atual = Uri.parse(web.getUrl() == null ? ENDERECO : web.getUrl());
        if (!"/app".equals(atual.getPath())) web.loadUrl(ENDERECO);
        else super.onBackPressed();
    }
}
