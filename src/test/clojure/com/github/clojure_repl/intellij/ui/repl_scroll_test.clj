(ns com.github.clojure-repl.intellij.ui.repl-scroll-test
  (:require
   [clojure.string :as str]
   [clojure.test :refer [deftest is testing use-fixtures]]
   [com.github.clojure-repl.intellij.configuration.factory.local :as config.factory.local]
   [com.github.clojure-repl.intellij.ui.repl :as ui.repl]
   [com.github.clojure-repl.intellij.utils :refer [repl-content
                                                   stop-all-configurations
                                                   wait-console-ui-creation]]
   [com.github.ericdallo.clj4intellij.app-manager :as app-manager]
   [com.github.ericdallo.clj4intellij.test :as clj4intellij.test])
  (:import
   [com.github.clojure_repl.intellij.configuration ReplRunConfigurationType]
   [com.intellij.execution ProgramRunnerUtil RunManager]
   [com.intellij.execution.executors DefaultRunExecutor]
   [com.intellij.openapi.util ThrowableComputable]
   [com.intellij.testFramework EdtTestUtil]))

(set! *warn-on-reflection* true)

(def fixtures* (atom nil))

(use-fixtures :once (fn [f]
                      (f)
                      (stop-all-configurations (.getProject @fixtures*))))

(defn- execute-configuration [configuration-instance]
  (ProgramRunnerUtil/executeConfiguration
   configuration-instance
   (DefaultRunExecutor/getRunExecutorInstance)))

(deftest repl-auto-scroll-test
  (let [project-name "clojure.core.scroll"
        fixture (clj4intellij.test/setup project-name)
        _ (reset! fixtures* fixture)
        deps-file (.createFile fixture "deps.edn" "{}")
        project (.getProject fixture)]
    (is (= project-name (.getName project)))
    (is deps-file)

    (app-manager/write-command-action
     project
     (fn [] (.openFileInEditor fixture deps-file)))

    (let [run-manager (RunManager/getInstance project)
          configuration (config.factory.local/configuration-factory (ReplRunConfigurationType.))
          configuration-instance (.createConfiguration run-manager "Local REPL" configuration)]
      (doto (-> configuration-instance .getConfiguration .getOptions)
        (.setProject project-name)
        (.setProjectType "clojure"))
      (execute-configuration configuration-instance))

    (wait-console-ui-creation project)

    (testing "append-output scrolls to end of document"
      (let [repl-content (repl-content project)]

        @(clj4intellij.test/dispatch-all-until
          {:cond-fn (fn [] (str/ends-with? (.getText repl-content) "user> "))})

        (dotimes [i 5]
          (ui.repl/append-output project (str "\n=> result-" i)))

        (clj4intellij.test/dispatch-all)

        (is (str/includes? (.getText repl-content) "=> result-4"))

        (EdtTestUtil/runInEdtAndGet
         (reify ThrowableComputable
           (compute [_]
             (let [editor (.getEditor repl-content)
                   doc-length (.getTextLength (.getDocument repl-content))
                   caret-offset (.getOffset (.getCaretModel editor))]
               (is (= doc-length caret-offset)))
             nil)))))))
