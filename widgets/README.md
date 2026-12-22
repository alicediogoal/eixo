# Widgets do Eixo

Três widgets (Meu dia, A pagar em 7 dias, Próximo compromisso) que leem a nuvem do Eixo. Nunca gravam nada.

- `index.html`: página de instalação, em https://alicediogoal.github.io/eixo/widgets/
- `iphone/eixo-widget.js`: código para o app Scriptable
- `android/`: app nativo. `EixoWidgets.apk` é a versão compilada e assinada

As regras (repetição de compromissos, contas em aberto etc.) existem em três lugares: `index.html` do Eixo, `iphone/eixo-widget.js` e `android/.../Model.java`. Ao mudar uma, mude as outras; os testes do Android comparam com o resultado do código do iPhone.

Para compilar: `EIXO_KS=<chave.jks> EIXO_KS_PASS=<senha> gradle testReleaseUnitTest assembleRelease`. Aumente `versionCode` a cada versão. A chave de assinatura não fica neste repositório; sem ela, o celular não aceita atualizar o app por cima.
